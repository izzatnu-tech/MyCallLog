package com.mycalllog.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

enum class TypeGroup(val ar: String, val en: String) {
    IN("واردة", "Incoming"), OUT("صادرة", "Outgoing"), MISSED("فائتة", "Missed"),
    REJECTED("مرفوضة", "Rejected"), BLOCKED("محظورة", "Blocked"), OTHER("أخرى", "Other");

    companion object {
        fun of(type: Int): TypeGroup = when (type) {
            1, 7 -> IN
            2 -> OUT
            3 -> MISSED
            5 -> REJECTED
            6 -> BLOCKED
            else -> OTHER
        }
    }

    fun sql(col: String = "c.type"): String = when (this) {
        IN -> "$col IN (1,7)"
        OUT -> "$col = 2"
        MISSED -> "$col = 3"
        REJECTED -> "$col = 5"
        BLOCKED -> "$col = 6"
        OTHER -> "$col NOT IN (1,2,3,5,6,7)"
    }
}

enum class PeriodKind(val ar: String) {
    ALL("الكل"), TODAY("اليوم"), YESTERDAY("أمس"), D7("آخر 7 أيام"), THIS_WEEK("هذا الأسبوع"),
    THIS_MONTH("هذا الشهر"), LAST_MONTH("الشهر الماضي"), THIS_YEAR("هذه السنة"), CUSTOM("مخصصة")
}

/** Relative periods are re-evaluated every time; custom dates are fixed. */
data class Period(val kind: PeriodKind = PeriodKind.ALL, val from: Long? = null, val to: Long? = null) {
    /** [from, to) in ms; null = open. */
    fun range(now: Long = System.currentTimeMillis()): Pair<Long?, Long?> {
        val c = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val today = c.timeInMillis
        return when (kind) {
            PeriodKind.ALL -> null to null
            PeriodKind.TODAY -> today to null
            PeriodKind.YESTERDAY -> { c.add(Calendar.DAY_OF_MONTH, -1); c.timeInMillis to today }
            PeriodKind.D7 -> { c.add(Calendar.DAY_OF_MONTH, -6); c.timeInMillis to null }
            PeriodKind.THIS_WEEK -> { c.set(Calendar.DAY_OF_WEEK, c.firstDayOfWeek); c.timeInMillis to null }
            PeriodKind.THIS_MONTH -> { c.set(Calendar.DAY_OF_MONTH, 1); c.timeInMillis to null }
            PeriodKind.LAST_MONTH -> {
                c.set(Calendar.DAY_OF_MONTH, 1); val end = c.timeInMillis
                c.add(Calendar.MONTH, -1); c.timeInMillis to end
            }
            PeriodKind.THIS_YEAR -> { c.set(Calendar.DAY_OF_YEAR, 1); c.timeInMillis to null }
            PeriodKind.CUSTOM -> from to to
        }
    }
}

/**
 * Duration buckets, non-overlapping, in seconds: [0,60) [60,300) [300,1800) [1800,∞).
 */
enum class DurBucket(val ar: String, val sql: String) {
    LT1("أقل من دقيقة", "(c.duration IS NOT NULL AND c.duration < 60)"),
    M1_5("1–5 دقائق", "(c.duration >= 60 AND c.duration < 300)"),
    M5_30("5–30 دقيقة", "(c.duration >= 300 AND c.duration < 1800)"),
    GT30("أكثر من 30 دقيقة", "(c.duration >= 1800)"),
    GT5("أكثر من 5 دقائق", "(c.duration >= 300)"),
}

enum class CallSort(val ar: String, val sql: String) {
    NEWEST("الأحدث", "c.date DESC"),
    OLDEST("الأقدم", "c.date ASC"),
    LONGEST("الأطول", "COALESCE(c.duration,-1) DESC, c.date DESC"),
    SHORTEST("الأقصر", "COALESCE(c.duration, 9999999999) ASC, c.date DESC"),
    NAME("الاسم", "COALESCE(cc.name, c.normNumber) COLLATE NOCASE ASC, c.date DESC"),
}

enum class GroupSort(val ar: String, val sql: String) {
    LAST("آخر اتصال", "lastDate DESC"),
    FIRST("أول اتصال", "firstDate ASC"),
    MOST("الأكثر عدداً", "cnt DESC, lastDate DESC"),
    LEAST("الأقل عدداً", "cnt ASC, lastDate DESC"),
    TOTAL("إجمالي المدة", "total DESC, lastDate DESC"),
    MISSED("الأكثر فائتة", "nMissed DESC, lastDate DESC"),
    NAME("الاسم", "COALESCE(contactName, normNumber) COLLATE NOCASE ASC"),
}

data class Filter(
    val period: Period = Period(),
    val types: Set<TypeGroup> = emptySet(),
    val sims: Set<String> = emptySet(),
    val durations: Set<DurBucket> = emptySet(),
    val minDur: Long? = null,
    val maxDur: Long? = null,
    /** null = any, true = saved in contacts, false = not saved. */
    val saved: Boolean? = null,
    val devices: Set<String> = emptySet(),
    val countries: Set<Int> = emptySet(),
    val tags: Set<Long> = emptySet(),
    val onlyUnknownData: Boolean = false,
    val onlySuspect: Boolean = false,
    val numbers: Set<String> = emptySet(),
    /** Explicit call ids (selection); not saved with named filters. */
    val ids: Set<Long> = emptySet(),
    val query: String = "",
) {
    val isDefault get() = this.copy(query = "") == Filter()

    fun activeCount(): Int {
        var n = 0
        if (period.kind != PeriodKind.ALL) n++
        if (types.isNotEmpty()) n++
        if (sims.isNotEmpty()) n++
        if (durations.isNotEmpty() || minDur != null || maxDur != null) n++
        if (saved != null) n++
        if (devices.isNotEmpty()) n++
        if (countries.isNotEmpty()) n++
        if (tags.isNotEmpty()) n++
        if (onlyUnknownData) n++
        if (onlySuspect) n++
        return n
    }

    /** WHERE clause over alias c (calls) and cc (contact_cache). OR inside a category, AND between. */
    fun where(args: MutableList<Any>): String {
        val parts = mutableListOf<String>()
        val (from, to) = period.range()
        if (from != null) { parts += "c.date >= ?"; args += from }
        if (to != null) { parts += "c.date < ?"; args += to }
        if (types.isNotEmpty()) parts += "(" + types.joinToString(" OR ") { it.sql() } + ")"
        if (sims.isNotEmpty()) {
            parts += "(" + sims.joinToString(" OR ") { "COALESCE(c.simLabel, CAST(c.simSlot AS TEXT), '') = ?" } + ")"
            args.addAll(sims)
        }
        val durParts = durations.map { it.sql }.toMutableList()
        if (minDur != null || maxDur != null) {
            val p = mutableListOf("c.duration IS NOT NULL")
            if (minDur != null) { p += "c.duration >= ?"; args += minDur }
            if (maxDur != null) { p += "c.duration <= ?"; args += maxDur }
            durParts += "(" + p.joinToString(" AND ") + ")"
        }
        if (durParts.isNotEmpty()) parts += "(" + durParts.joinToString(" OR ") + ")"
        when (saved) {
            true -> parts += "cc.name IS NOT NULL"
            false -> parts += "cc.name IS NULL"
            null -> {}
        }
        if (devices.isNotEmpty()) {
            parts += "c.deviceId IN (" + devices.joinToString(",") { "?" } + ")"; args.addAll(devices)
        }
        if (countries.isNotEmpty()) {
            parts += "c.countryCode IN (" + countries.joinToString(",") { "?" } + ")"; args.addAll(countries)
        }
        if (tags.isNotEmpty()) {
            val q = tags.joinToString(",") { "?" }
            parts += "(EXISTS (SELECT 1 FROM call_tags t WHERE t.callId = c.id AND t.tagId IN ($q)) OR " +
                    "EXISTS (SELECT 1 FROM number_tags n WHERE n.normNumber = c.normNumber AND n.tagId IN ($q)))"
            args.addAll(tags); args.addAll(tags)
        }
        if (onlyUnknownData) parts += "(c.duration IS NULL OR c.normNumber = 'unknown' OR c.type NOT IN (1,2,3,4,5,6,7))"
        if (onlySuspect) parts += "c.suspect = 1"
        if (numbers.isNotEmpty()) {
            parts += "c.normNumber IN (" + numbers.joinToString(",") { "?" } + ")"; args.addAll(numbers)
        }
        if (ids.isNotEmpty()) parts += "c.id IN (" + ids.joinToString(",") + ")"
        val q = query.trim()
        if (q.isNotEmpty()) {
            val or = mutableListOf<String>()
            for (p in Normalize.digitPatterns(q)) { or += "c.normNumber LIKE ?"; args += "%$p%" }
            val t = Normalize.text(q)
            if (t.isNotEmpty()) {
                or += "cc.nameNorm LIKE ?"; args += "%$t%"
                or += "EXISTS (SELECT 1 FROM name_history h WHERE h.normNumber = c.normNumber AND h.nameNorm LIKE ?)"; args += "%$t%"
                or += "EXISTS (SELECT 1 FROM number_tags nt JOIN tags tg ON tg.id = nt.tagId WHERE nt.normNumber = c.normNumber AND tg.name LIKE ?)"; args += "%$q%"
                or += "EXISTS (SELECT 1 FROM call_tags ct JOIN tags tg ON tg.id = ct.tagId WHERE ct.callId = c.id AND tg.name LIKE ?)"; args += "%$q%"
            }
            if (or.isNotEmpty()) parts += "(" + or.joinToString(" OR ") + ")"
        }
        return if (parts.isEmpty()) "1=1" else parts.joinToString(" AND ")
    }

    fun toJson(): String = JSONObject().apply {
        put("pk", period.kind.name); period.from?.let { put("pf", it) }; period.to?.let { put("pt", it) }
        put("types", JSONArray(types.map { it.name }))
        put("sims", JSONArray(sims.toList()))
        put("durs", JSONArray(durations.map { it.name }))
        minDur?.let { put("min", it) }; maxDur?.let { put("max", it) }
        saved?.let { put("saved", it) }
        put("devices", JSONArray(devices.toList()))
        put("countries", JSONArray(countries.toList()))
        put("tags", JSONArray(tags.toList()))
        put("unk", onlyUnknownData); put("sus", onlySuspect)
    }.toString()

    companion object {
        fun fromJson(s: String): Filter = try {
            val o = JSONObject(s)
            fun strs(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            Filter(
                period = Period(PeriodKind.valueOf(o.optString("pk", "ALL")),
                    if (o.has("pf")) o.getLong("pf") else null, if (o.has("pt")) o.getLong("pt") else null),
                types = strs("types").mapNotNull { runCatching { TypeGroup.valueOf(it) }.getOrNull() }.toSet(),
                sims = strs("sims").toSet(),
                durations = strs("durs").mapNotNull { runCatching { DurBucket.valueOf(it) }.getOrNull() }.toSet(),
                minDur = if (o.has("min")) o.getLong("min") else null,
                maxDur = if (o.has("max")) o.getLong("max") else null,
                saved = if (o.has("saved")) o.getBoolean("saved") else null,
                devices = strs("devices").toSet(),
                countries = strs("countries").mapNotNull { it.toIntOrNull() }.toSet(),
                tags = strs("tags").mapNotNull { it.toLongOrNull() }.toSet(),
                onlyUnknownData = o.optBoolean("unk"), onlySuspect = o.optBoolean("sus"),
            )
        } catch (e: Exception) { Filter() }
    }
}
