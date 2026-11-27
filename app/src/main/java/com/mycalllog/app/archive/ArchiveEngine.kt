package com.mycalllog.app.archive

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.mycalllog.app.Prefs
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.CallEntity
import com.mycalllog.app.data.ContactCache
import com.mycalllog.app.data.DeviceInfo
import com.mycalllog.app.data.HealthEvent
import com.mycalllog.app.data.NameHistory
import com.mycalllog.app.data.Normalize
import com.mycalllog.app.data.SimSeen
import java.security.MessageDigest
import java.util.Locale

data class SyncResult(val found: Int, val added: Int, val duplicates: Int, val suspect: Int, val enriched: Int)

/**
 * Copies the phone's call log into the archive. One-way: never writes to the phone's log.
 */
object ArchiveEngine {

    private val lock = Any()

    fun hasCallLog(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    fun hasContacts(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun hasPhoneState(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("HardwareIds")
    fun deviceId(ctx: Context): String {
        val aid = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "x"
        val h = MessageDigest.getInstance("SHA-256").digest("$aid|${Build.MANUFACTURER}|${Build.MODEL}".toByteArray())
        return "dev-" + h.take(6).joinToString("") { "%02x".format(it) }
    }

    fun deviceLabel(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    fun region(ctx: Context): String? {
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val r = tm?.simCountryIso?.takeIf { it.isNotBlank() } ?: tm?.networkCountryIso?.takeIf { it.isNotBlank() }
        return (r ?: Locale.getDefault().country).takeIf { it.isNotBlank() }?.uppercase()
    }

    private data class SimMeta(val slot: Int?, val label: String?, val operator: String?, val number: String?)

    /** phoneAccountId -> SIM meta, using only what the system reports. */
    @SuppressLint("MissingPermission")
    private fun simMap(ctx: Context): Map<String, SimMeta> {
        val out = HashMap<String, SimMeta>()
        if (!hasPhoneState(ctx)) return out
        try {
            val sm = ctx.getSystemService(SubscriptionManager::class.java) ?: return out
            val subs = sm.activeSubscriptionInfoList ?: emptyList()
            val bySub = subs.associateBy { it.subscriptionId }
            for (s in subs) {
                val meta = SimMeta(s.simSlotIndex + 1, s.displayName?.toString(), s.carrierName?.toString(),
                    runCatching { @Suppress("DEPRECATION") s.number }.getOrNull()?.takeIf { it.isNotBlank() })
                out[s.subscriptionId.toString()] = meta
                runCatching { s.iccId }.getOrNull()?.takeIf { it.isNotBlank() }?.let { out[it] = meta }
            }
            if (Build.VERSION.SDK_INT >= 30) {
                val tel = ctx.getSystemService(TelecomManager::class.java)
                val tm = ctx.getSystemService(TelephonyManager::class.java)
                tel?.callCapablePhoneAccounts?.forEach { h ->
                    val subId = runCatching { tm.getSubscriptionId(h) }.getOrNull()
                    val m = subId?.let { bySub[it] }
                    if (m != null) out[h.id] = SimMeta(m.simSlotIndex + 1, m.displayName?.toString(), m.carrierName?.toString(), null)
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun tech(features: Int): String? {
        if (features <= 0) return null
        val p = mutableListOf<String>()
        if (features and CallLog.Calls.FEATURES_WIFI != 0) p += "Wi-Fi"
        else if (features and CallLog.Calls.FEATURES_HD_CALL != 0) p += "VoLTE"
        if (features and CallLog.Calls.FEATURES_VIDEO != 0) p += "Video"
        return p.joinToString(" · ").ifEmpty { null }
    }

    /**
     * @param full scan everything still in the phone's log (completeness check), otherwise only recent.
     */
    fun sync(ctx: Context, full: Boolean, source: String = "phone"): SyncResult = synchronized(lock) {
        val app = ctx.applicationContext
        if (!hasCallLog(app)) throw SecurityException("no_call_log_permission")
        val db = AppDb.get(app)
        val dao = db.calls()
        val meta = db.meta()
        val prefs = Prefs.get(app)
        val dev = deviceId(app)
        if (prefs.installTime == 0L) prefs.installTime = System.currentTimeMillis()
        meta.upsertDevice(DeviceInfo(dev, deviceLabel(), meta.devices().firstOrNull { it.deviceId == dev }?.firstSeen ?: System.currentTimeMillis()))

        val region = region(app)
        val sims = simMap(app)
        val last = dao.maxPhoneDate(dev)
        val from = if (full || last == null) 0L else last - 3L * 24 * 3600 * 1000
        val liveSince = prefs.installTime - 3600_000L

        val proj = arrayOf(
            CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE,
            CallLog.Calls.DURATION, CallLog.Calls.PHONE_ACCOUNT_ID, CallLog.Calls.FEATURES,
            CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.COUNTRY_ISO,
        )
        var found = 0; var added = 0; var dup = 0; var sus = 0; var enriched = 0
        val touched = HashSet<String>()
        val cur = app.contentResolver.query(CallLog.Calls.CONTENT_URI, proj, "${CallLog.Calls.DATE} >= ?",
            arrayOf(from.toString()), "${CallLog.Calls.DATE} ASC") ?: return SyncResult(0, 0, 0, 0, 0)
        cur.use { c ->
            val iId = 0; val iNum = 1; val iName = 2; val iType = 3; val iDate = 4; val iDur = 5; val iAcc = 6
            val iFeat = 7; val iPres = 8; val iIso = 9
            var batch = 0
            db.beginTransaction()
            try {
                while (c.moveToNext()) {
                    found++
                    val sid = c.getLong(iId)
                    val raw = c.getString(iNum) ?: ""
                    val name = c.getString(iName)?.trim()?.takeIf { it.isNotEmpty() }
                    val type = c.getInt(iType)
                    val date = c.getLong(iDate)
                    val dur: Long? = if (c.isNull(iDur)) null else c.getLong(iDur)
                    val acc = c.getString(iAcc)
                    val feat = if (c.isNull(iFeat)) 0 else c.getInt(iFeat)
                    val pres = if (c.isNull(iPres)) null else c.getInt(iPres)
                    val iso = c.getString(iIso)?.takeIf { it.isNotBlank() } ?: region
                    val parsed = if (pres != null && pres != CallLog.Calls.PRESENTATION_ALLOWED) Normalize.Parsed(Normalize.UNKNOWN, null) else Normalize.number(raw, iso)
                    val fp = Normalize.fingerprint(parsed.norm, date, type, dur)
                    val sim = acc?.let { sims[it] }
                    // Operator is only trusted for calls captured live (current SIM state = call-time state).
                    val live = date >= liveSince
                    val op = if (live) sim?.operator else null

                    if (name != null) recordName(meta, parsed.norm, name, date)
                    if (dao.countSource(dev, sid, date) > 0 || dao.countFingerprint(fp) > 0) {
                        dup++
                        enriched += dao.fillMissing(fp, sim?.label, sim?.slot, op, tech(feat), acc, name, sid, parsed.countryCode)
                    } else {
                        val suspect = dao.countNear(parsed.norm, date - 2000, date + 2000) > 0
                        val id = dao.insertIgnore(
                            CallEntity(
                                sourceId = sid, deviceId = dev, rawNumber = raw, normNumber = parsed.norm,
                                countryCode = parsed.countryCode, nameAtCall = name, type = type, date = date, duration = dur,
                                phoneAccountId = acc, simSlot = sim?.slot, simLabel = sim?.label, operatorName = op,
                                tech = tech(feat), presentation = pres, importSource = source, fingerprint = fp, suspect = suspect,
                            )
                        )
                        if (id > 0) { added++; if (suspect) sus++; touched += parsed.norm } else dup++
                    }
                    if (sim != null && acc != null) recordSim(meta, acc, sim, date)
                    if (++batch % 500 == 0) {
                        db.setTransactionSuccessful(); db.endTransaction(); db.beginTransaction()
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        if (hasContacts(app)) refreshContacts(app, touched.toList())
        val now = System.currentTimeMillis()
        prefs.lastSuccess = now
        prefs.failures = 0
        prefs.lastError = ""
        if (full) { prefs.lastFullCheck = now; prefs.lastFullFound = found.toLong(); prefs.lastFullAdded = added.toLong() }
        if (added > 0) log(app, "INFO", "SYNC", "added=$added dup=$dup suspect=$sus full=$full")
        SyncResult(found, added, dup, sus, enriched)
    }

    fun recordName(meta: com.mycalllog.app.data.MetaDao, norm: String, name: String, date: Long) {
        val ex = meta.getName(norm, name)
        meta.upsertName(
            NameHistory(norm, name, Normalize.text(name),
                firstSeen = minOf(ex?.firstSeen ?: date, date), lastSeen = maxOf(ex?.lastSeen ?: date, date))
        )
    }

    private fun recordSim(meta: com.mycalllog.app.data.MetaDao, acc: String, s: SimMeta, date: Long) {
        val label = s.label ?: ""; val op = s.operator ?: ""
        val ex = meta.sim(acc, label, op)
        if (ex == null || date > ex.lastSeen || date < ex.firstSeen)
            meta.upsertSim(SimSeen(acc, s.slot, label, op, s.number,
                minOf(ex?.firstSeen ?: date, date), maxOf(ex?.lastSeen ?: date, date)))
    }

    /** Updates the current contact name/photo for numbers that have archived calls (no address-book import). */
    fun refreshContacts(ctx: Context, numbers: List<String>? = null) {
        if (!hasContacts(ctx)) return
        val db = AppDb.get(ctx)
        val list = numbers ?: db.calls().distinctNumbers()
        val now = System.currentTimeMillis()
        for (n in list) {
            if (n == Normalize.UNKNOWN) continue
            val raw = db.calls().latestRaw(n) ?: n
            try {
                val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(raw))
                ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI, ContactsContract.PhoneLookup.LOOKUP_KEY,
                    ContactsContract.PhoneLookup._ID), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val name = c.getString(0)
                        val lookup = ContactsContract.Contacts.getLookupUri(c.getLong(3), c.getString(2))?.toString()
                        db.meta().upsertContact(ContactCache(n, name, Normalize.text(name), c.getString(1), lookup, now))
                        if (!name.isNullOrBlank()) recordName(db.meta(), n, name, now)
                    } else db.meta().deleteContact(n)
                }
            } catch (_: Exception) {
            }
        }
        if (numbers == null) Prefs.get(ctx).lastContactsRefresh = now
    }

    fun log(ctx: Context, level: String, code: String, msg: String) {
        try {
            val m = AppDb.get(ctx).meta()
            m.log(HealthEvent(time = System.currentTimeMillis(), level = level, code = code, message = msg.take(300)))
            m.trimLog(System.currentTimeMillis() - 60L * 24 * 3600 * 1000)
        } catch (_: Exception) {
        }
    }
}
