package com.mycalllog.app.data

import com.google.i18n.phonenumbers.PhoneNumberUtil

/** Number and text normalization. Never guesses: if it cannot parse safely it keeps digits. */
object Normalize {

    private val util: PhoneNumberUtil by lazy { PhoneNumberUtil.getInstance() }

    const val UNKNOWN = "unknown"

    /** ٠١٢٣ / ۰۱۲۳ → 0123 */
    fun asciiDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            sb.append(
                when (ch) {
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    fun digitsOnly(s: String): String = asciiDigits(s).filter { it in '0'..'9' }

    data class Parsed(val norm: String, val countryCode: Int?)

    /**
     * @param region the SIM/network country (e.g. "JO") used only to read local formats like 079...
     */
    fun number(raw: String?, region: String?): Parsed {
        if (raw == null) return Parsed(UNKNOWN, null)
        val cleaned = asciiDigits(raw).trim()
        // Android uses -1/-2/-3 for unknown/private/payphone.
        if (cleaned.matches(Regex("^-\\d$"))) return Parsed(UNKNOWN, null)
        val digits = cleaned.filter { it in '0'..'9' }
        if (digits.isEmpty()) return Parsed(UNKNOWN, null)
        val plus = cleaned.trimStart().startsWith("+")
        // Short codes / service numbers: keep as-is.
        if (!plus && digits.length <= 6) return Parsed(digits, null)
        try {
            val reg = region?.uppercase()?.takeIf { it.length == 2 } ?: "ZZ"
            val input = if (plus) "+$digits" else if (digits.startsWith("00")) "+" + digits.drop(2) else digits
            if (!input.startsWith("+") && reg == "ZZ") return Parsed(digits, null)
            val p = util.parse(input, reg)
            if (util.isPossibleNumber(p)) {
                return Parsed(util.format(p, PhoneNumberUtil.PhoneNumberFormat.E164), p.countryCode)
            }
        } catch (_: Exception) {
        }
        return Parsed(if (plus) "+$digits" else digits, null)
    }

    /** Arabic text normalization for search: no diacritics, unified alef/ya/ta marbuta, lowercase. */
    fun text(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        val sb = StringBuilder(s.length)
        for (ch in asciiDigits(s)) {
            when (ch) {
                in 'ً'..'ٟ', 'ٰ', 'ـ' -> {} // tashkeel, tatweel
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().trim()
    }

    /** Patterns a search for digits should match against the stored normalized number. */
    fun digitPatterns(q: String): List<String> {
        val d = digitsOnly(q)
        if (d.isEmpty()) return emptyList()
        val out = linkedSetOf(d)
        if (d.startsWith("00") && d.length > 2) out.add(d.drop(2))
        if (d.startsWith("0") && d.length > 1) out.add(d.drop(1))
        return out.toList()
    }

    fun fingerprint(norm: String, date: Long, type: Int, duration: Long?): String =
        "$norm|$date|$type|${duration ?: -1}"
}
