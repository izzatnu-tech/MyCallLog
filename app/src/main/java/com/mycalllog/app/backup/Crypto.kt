package com.mycalllog.app.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM, chunked so large archives never need to fit in memory.
 * File: MAGIC | ver | saltP(16) | wrapP(60) | saltR(16) | wrapR(60) | prefix(8) | chunks...
 * Each chunk: len(int) | GCM(ciphertext+tag) with nonce = prefix||counter and AAD = counter||lastFlag.
 * The master key (MK) is wrapped twice: by the password and by the recovery key.
 */
object Crypto {
    val MAGIC = "MYLOGBK".toByteArray()
    const val VERSION = 1
    const val ITER = 210_000
    const val CHUNK = 256 * 1024
    private val rnd = SecureRandom()

    fun random(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }

    fun kek(secret: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(secret.trim().toCharArray(), salt, ITER, 256)
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(k, "AES")
    }

    fun wrap(kek: SecretKey, data: ByteArray): ByteArray {
        val iv = random(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(128, iv))
        return iv + c.doFinal(data)
    }

    fun unwrap(kek: SecretKey, blob: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(128, blob.copyOfRange(0, 12)))
        return c.doFinal(blob.copyOfRange(12, blob.size))
    }

    /** Recovery key shown to the user once: 25 chars in groups. */
    fun newRecoveryKey(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val b = random(25)
        return b.map { alphabet[(it.toInt() and 0xff) % alphabet.length] }.joinToString("").chunked(5).joinToString("-")
    }

    fun normRecovery(s: String) = s.uppercase().filter { it.isLetterOrDigit() }

    data class KeyMaterial(val mk: ByteArray, val saltP: ByteArray, val wrapP: ByteArray, val saltR: ByteArray, val wrapR: ByteArray)

    fun create(password: String, recovery: String): KeyMaterial {
        val mk = random(32); val sp = random(16); val sr = random(16)
        return KeyMaterial(mk, sp, wrap(kek(password, sp), mk), sr, wrap(kek(normRecovery(recovery), sr), mk))
    }

    fun writeHeader(out: OutputStream, km: KeyMaterial): ByteArray {
        val d = DataOutputStream(out)
        d.write(MAGIC); d.writeByte(VERSION)
        d.write(km.saltP); d.write(km.wrapP); d.write(km.saltR); d.write(km.wrapR)
        val prefix = random(8); d.write(prefix); d.flush()
        return prefix
    }

    class Header(val saltP: ByteArray, val wrapP: ByteArray, val saltR: ByteArray, val wrapR: ByteArray, val prefix: ByteArray)

    fun readHeader(inp: InputStream): Header {
        val d = DataInputStream(inp)
        val m = ByteArray(MAGIC.size); d.readFully(m)
        if (!m.contentEquals(MAGIC)) throw BackupException("ليس ملف نسخة MyLog")
        val v = d.readUnsignedByte()
        if (v > VERSION) throw BackupException("إصدار النسخة أحدث من التطبيق")
        fun r(n: Int) = ByteArray(n).also { d.readFully(it) }
        return Header(r(16), r(60), r(16), r(60), r(8))
    }

    /** Try password, then recovery key. */
    fun openKey(h: Header, secret: String): ByteArray {
        runCatching { return unwrap(kek(secret, h.saltP), h.wrapP) }
        runCatching { return unwrap(kek(normRecovery(secret), h.saltR), h.wrapR) }
        throw BackupException("كلمة المرور أو مفتاح الاسترداد غير صحيح")
    }

    private fun nonce(prefix: ByteArray, counter: Int) = prefix + ByteBuffer.allocate(4).putInt(counter).array()
    private fun aad(counter: Int, last: Boolean) = ByteBuffer.allocate(5).putInt(counter).put(if (last) 1 else 0).array()

    class EncOut(private val out: OutputStream, mk: ByteArray, private val prefix: ByteArray) : OutputStream() {
        private val key = SecretKeySpec(mk, "AES")
        private val buf = ByteArray(CHUNK); private var n = 0; private var counter = 0
        private val d = DataOutputStream(out)
        override fun write(b: Int) { if (n == CHUNK) flushChunk(false); buf[n++] = b.toByte() }
        override fun write(b: ByteArray, off: Int, len: Int) {
            var o = off; var l = len
            while (l > 0) { if (n == CHUNK) flushChunk(false); val k = minOf(l, CHUNK - n); System.arraycopy(b, o, buf, n, k); n += k; o += k; l -= k }
        }
        private fun flushChunk(last: Boolean) {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce(prefix, counter)))
            c.updateAAD(aad(counter, last))
            val ct = c.doFinal(buf, 0, n)
            d.writeInt(ct.size); d.write(ct); counter++; n = 0
        }
        override fun close() { flushChunk(true); d.flush(); out.close() }
    }

    class DecIn(inp: InputStream, mk: ByteArray, private val prefix: ByteArray) : InputStream() {
        private val key = SecretKeySpec(mk, "AES")
        private val d = DataInputStream(inp)
        private var cur = ByteArray(0); private var pos = 0; private var counter = 0; private var done = false
        private fun next(): Boolean {
            if (done) return false
            val len = try { d.readInt() } catch (e: EOFException) { throw BackupException("الملف ناقص أو تالف") }
            if (len < 16 || len > CHUNK + 16) throw BackupException("الملف تالف")
            val ct = ByteArray(len); d.readFully(ct)
            // Determine if this is the last chunk: try as non-last first, then last.
            val plain = runCatching { dec(ct, false) }.getOrNull() ?: run { done = true; runCatching { dec(ct, true) }.getOrNull() }
                ?: throw BackupException("فشل التحقق من سلامة الملف (تالف أو معدّل)")
            counter++; cur = plain; pos = 0
            return true
        }
        private fun dec(ct: ByteArray, last: Boolean): ByteArray {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce(prefix, counter)))
            c.updateAAD(aad(counter, last)); return c.doFinal(ct)
        }
        override fun read(): Int { while (pos >= cur.size) if (!next()) return -1; return cur[pos++].toInt() and 0xff }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= cur.size) if (!next()) return -1
            val k = minOf(len, cur.size - pos); System.arraycopy(cur, pos, b, off, k); pos += k; return k
        }
        /** True if the final authenticated chunk was reached (no truncation). */
        fun complete() = done
    }

    // ---- Android Keystore: protects the master key at rest on this phone ----
    private const val KS_ALIAS = "mylog_backup_mk"

    private fun ksKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KS_ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(KS_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return g.generateKey()
    }

    fun sealLocal(data: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, ksKey())
        return Base64.encodeToString(c.iv + c.doFinal(data), Base64.NO_WRAP)
    }

    fun openLocal(s: String): ByteArray {
        val b = Base64.decode(s, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, ksKey(), GCMParameterSpec(128, b.copyOfRange(0, 12)))
        return c.doFinal(b.copyOfRange(12, b.size))
    }

    fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
    fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
}

class BackupException(msg: String) : Exception(msg)
