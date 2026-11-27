package com.mycalllog.app.data

import android.content.Context
import androidx.sqlite.db.SimpleSQLiteQuery

data class Summary(
    val count: Long = 0, val total: Long = 0, val answered: Long = 0, val avgAnswered: Long = 0, val longest: Long = 0,
    val distinct: Long = 0, val nIn: Long = 0, val nOut: Long = 0, val nMissed: Long = 0, val nRejected: Long = 0,
    val nBlocked: Long = 0, val nOther: Long = 0, val durIn: Long = 0, val durOut: Long = 0, val unknownDur: Long = 0,
    val first: Long = 0, val last: Long = 0,
) {
    fun pct(n: Long) = if (count == 0L) 0.0 else n * 100.0 / count
}

data class Bucket(val key: String, val count: Long, val duration: Long)
data class NumberStat(val norm: String, val raw: String, val name: String?, val lastName: String?, val count: Long, val duration: Long, val value: Long)
data class Callback(val missed: Long, val calledBack: Long, val avgGapSec: Long)
data class Gap(val from: Long, val to: Long)

enum class Gran(val ar: String, val fmt: String) {
    DAY("يومي", "%Y-%m-%d"), MONTH("شهري", "%Y-%m"), YEAR("سنوي", "%Y"), HOUR("الساعة", "%H"), WEEKDAY("اليوم", "%w")
}

enum class TopBy(val ar: String, val expr: String) {
    COUNT("الأكثر اتصالاً", "COUNT(*)"),
    DURATION("الأطول مدة", "COALESCE(SUM(c.duration),0)"),
    OUT("الأكثر اتصالاً منك", "SUM(CASE WHEN c.type=2 THEN 1 ELSE 0 END)"),
    IN("الأكثر استقبالاً", "SUM(CASE WHEN c.type IN (1,7) THEN 1 ELSE 0 END)"),
    MISSED("الأكثر فائتة", "SUM(CASE WHEN c.type=3 THEN 1 ELSE 0 END)"),
}

/** All analytics are computed locally from the archive and can always be rebuilt. */
class StatsRepo(val context: Context) {
    private val db = AppDb.get(context)
    private val r get() = db.openHelper.readableDatabase

    private fun w(f: Filter): Pair<String, Array<Any>> { val a = mutableListOf<Any>(); val s = f.where(a); return s to a.toTypedArray() }

    fun summary(f: Filter): Summary {
        val (w, a) = w(f)
        val sql = """SELECT COUNT(*), COALESCE(SUM(c.duration),0),
            SUM(CASE WHEN c.type IN (1,2,7) AND c.duration > 0 THEN 1 ELSE 0 END),
            COALESCE(SUM(CASE WHEN c.type IN (1,2,7) AND c.duration > 0 THEN c.duration ELSE 0 END),0),
            COALESCE(MAX(c.duration),0), COUNT(DISTINCT c.normNumber),
            SUM(CASE WHEN c.type IN (1,7) THEN 1 ELSE 0 END), SUM(CASE WHEN c.type=2 THEN 1 ELSE 0 END),
            SUM(CASE WHEN c.type=3 THEN 1 ELSE 0 END), SUM(CASE WHEN c.type=5 THEN 1 ELSE 0 END),
            SUM(CASE WHEN c.type=6 THEN 1 ELSE 0 END), SUM(CASE WHEN c.type NOT IN (1,2,3,5,6,7) THEN 1 ELSE 0 END),
            COALESCE(SUM(CASE WHEN c.type IN (1,7) THEN c.duration ELSE 0 END),0), COALESCE(SUM(CASE WHEN c.type=2 THEN c.duration ELSE 0 END),0),
            SUM(CASE WHEN c.duration IS NULL AND c.type NOT IN (3,5,6) THEN 1 ELSE 0 END), COALESCE(MIN(c.date),0), COALESCE(MAX(c.date),0)
            ${Sql.FROM} WHERE $w"""
        r.query(SimpleSQLiteQuery(sql, a)).use { c ->
            if (!c.moveToFirst()) return Summary()
            val answered = c.getLong(2); val ansDur = c.getLong(3)
            return Summary(c.getLong(0), c.getLong(1), answered, if (answered > 0) ansDur / answered else 0, c.getLong(4), c.getLong(5),
                c.getLong(6), c.getLong(7), c.getLong(8), c.getLong(9), c.getLong(10), c.getLong(11), c.getLong(12), c.getLong(13),
                c.getLong(14), c.getLong(15), c.getLong(16))
        }
    }

    fun series(f: Filter, g: Gran): List<Bucket> {
        val (w, a) = w(f)
        val sql = "SELECT strftime('${g.fmt}', c.date/1000, 'unixepoch', 'localtime') AS k, COUNT(*), COALESCE(SUM(c.duration),0) ${Sql.FROM} WHERE $w GROUP BY k ORDER BY k"
        return r.query(SimpleSQLiteQuery(sql, a)).use { c -> buildList { while (c.moveToNext()) add(Bucket(c.getString(0) ?: "", c.getLong(1), c.getLong(2))) } }
    }

    /** 7×24 counts: [weekday 0=Sunday][hour]. */
    fun heatmap(f: Filter): Array<LongArray> {
        val (w, a) = w(f)
        val m = Array(7) { LongArray(24) }
        val sql = "SELECT CAST(strftime('%w', c.date/1000, 'unixepoch', 'localtime') AS INTEGER), CAST(strftime('%H', c.date/1000, 'unixepoch', 'localtime') AS INTEGER), COUNT(*) ${Sql.FROM} WHERE $w GROUP BY 1, 2"
        r.query(SimpleSQLiteQuery(sql, a)).use { c -> while (c.moveToNext()) m[c.getInt(0)][c.getInt(1)] = c.getLong(2) }
        return m
    }

    fun top(f: Filter, by: TopBy, limit: Int = 10): List<NumberStat> {
        val (w, a) = w(f)
        val sql = """SELECT c.normNumber, (SELECT c2.rawNumber FROM calls c2 WHERE c2.normNumber=c.normNumber ORDER BY c2.date DESC LIMIT 1),
            MAX(cc.name), (SELECT h.name FROM name_history h WHERE h.normNumber=c.normNumber ORDER BY h.lastSeen DESC LIMIT 1),
            COUNT(*), COALESCE(SUM(c.duration),0), ${by.expr} AS v ${Sql.FROM} WHERE $w GROUP BY c.normNumber HAVING v > 0 ORDER BY v DESC LIMIT $limit"""
        return numberStats(sql, a)
    }

    private fun numberStats(sql: String, a: Array<Any>) = r.query(SimpleSQLiteQuery(sql, a)).use { c ->
        buildList { while (c.moveToNext()) add(NumberStat(c.getString(0), c.getString(1) ?: "", c.getString(2), c.getString(3), c.getLong(4), c.getLong(5), c.getLong(6))) }
    }

    /** Numbers whose first archived call falls inside the filter's period. */
    fun newNumbers(f: Filter, limit: Int = 50): List<NumberStat> {
        val (from, to) = f.period.range()
        val (w, a) = w(f)
        val sql = """SELECT c.normNumber, MAX(c.rawNumber), MAX(cc.name), NULL, COUNT(*), COALESCE(SUM(c.duration),0),
            (SELECT MIN(x.date) FROM calls x WHERE x.normNumber=c.normNumber) AS fst ${Sql.FROM} WHERE $w GROUP BY c.normNumber
            HAVING fst >= ${from ?: 0} ${to?.let { "AND fst < $it" } ?: ""} ORDER BY fst DESC LIMIT $limit"""
        return numberStats(sql, a)
    }

    /** Numbers with calls before the period but none inside it (needs a period). */
    fun lapsed(f: Filter, minCalls: Int = 3, limit: Int = 50): List<NumberStat> {
        val (from, _) = f.period.range()
        if (from == null) return emptyList()
        val base = f.copy(period = Period(PeriodKind.CUSTOM, null, from))
        val (w, a) = w(base)
        val (wi, ai) = w(f.copy(numbers = emptySet()))
        val sql = """SELECT c.normNumber, MAX(c.rawNumber), MAX(cc.name), NULL, COUNT(*), COALESCE(SUM(c.duration),0), MAX(c.date)
            ${Sql.FROM} WHERE $w GROUP BY c.normNumber HAVING COUNT(*) >= $minCalls
            AND c.normNumber NOT IN (SELECT c.normNumber ${Sql.FROM} WHERE $wi) ORDER BY MAX(c.date) DESC LIMIT $limit"""
        return numberStats(sql, arrayOf(*a, *ai))
    }

    fun oneTime(f: Filter, limit: Int = 50): List<NumberStat> {
        val (w, a) = w(f)
        val sql = """SELECT c.normNumber, MAX(c.rawNumber), MAX(cc.name), NULL, COUNT(*), COALESCE(SUM(c.duration),0), MAX(c.date)
            ${Sql.FROM} WHERE $w GROUP BY c.normNumber HAVING (SELECT COUNT(*) FROM calls x WHERE x.normNumber=c.normNumber) = 1
            ORDER BY MAX(c.date) DESC LIMIT $limit"""
        return numberStats(sql, a)
    }

    fun countOneTime(f: Filter): Long {
        val (w, a) = w(f)
        return db.calls().longValue(SimpleSQLiteQuery("SELECT COUNT(*) FROM (SELECT c.normNumber ${Sql.FROM} WHERE $w GROUP BY c.normNumber HAVING (SELECT COUNT(*) FROM calls x WHERE x.normNumber=c.normNumber) = 1)", a)) ?: 0
    }

    fun groupBy(f: Filter, expr: String): List<Bucket> {
        val (w, a) = w(f)
        val sql = "SELECT $expr AS k, COUNT(*), COALESCE(SUM(c.duration),0) ${Sql.FROM} WHERE $w GROUP BY k ORDER BY COUNT(*) DESC"
        return r.query(SimpleSQLiteQuery(sql, a)).use { c -> buildList { while (c.moveToNext()) add(Bucket(c.getString(0) ?: "غير متاح", c.getLong(1), c.getLong(2))) } }
    }

    fun bySim(f: Filter) = groupBy(f, "COALESCE(c.simLabel, CASE WHEN c.simSlot IS NOT NULL THEN 'SIM ' || c.simSlot END, 'غير متاح')")
    fun byOperator(f: Filter) = groupBy(f, "COALESCE(c.operatorName, 'غير متاح')")
    fun byTech(f: Filter) = groupBy(f, "COALESCE(c.tech, 'غير متاح')")
    fun byDevice(f: Filter) = groupBy(f, "COALESCE((SELECT d.label FROM devices d WHERE d.deviceId = c.deviceId), c.deviceId)")
    fun byCountry(f: Filter) = groupBy(f, "CASE WHEN c.countryCode IS NULL THEN 'غير متاح' ELSE '+' || c.countryCode END")
    fun bySaved(f: Filter) = groupBy(f, "CASE WHEN cc.name IS NULL THEN 'غير محفوظ' ELSE 'محفوظ' END")
    fun byTag(f: Filter) = groupBy(f, "COALESCE((SELECT GROUP_CONCAT(t.name, '، ') FROM number_tags nt JOIN tags t ON t.id = nt.tagId WHERE nt.normNumber = c.normNumber), 'بدون تصنيف')")
    fun durationDist(f: Filter) = groupBy(f, """CASE WHEN c.type IN (3,5,6) THEN '—' WHEN c.duration IS NULL THEN 'غير متاح'
        WHEN c.duration < 60 THEN '1 <' WHEN c.duration < 300 THEN '1–5' WHEN c.duration < 1800 THEN '5–30' ELSE '30+' END""")

    /** After a missed call: did an outgoing call to the same number follow (within 7 days)? Not proof of an answer. */
    fun callback(f: Filter): Callback {
        val (w, a) = w(f.copy(types = setOf(TypeGroup.MISSED)))
        val sql = """SELECT COUNT(*), SUM(CASE WHEN nxt IS NOT NULL THEN 1 ELSE 0 END), AVG(CASE WHEN nxt IS NOT NULL THEN (nxt - d) / 1000 END) FROM (
            SELECT c.date AS d, (SELECT MIN(o.date) FROM calls o WHERE o.normNumber = c.normNumber AND o.type = 2 AND o.date > c.date AND o.date < c.date + 604800000) AS nxt
            ${Sql.FROM} WHERE $w AND c.normNumber <> 'unknown')"""
        return r.query(SimpleSQLiteQuery(sql, a)).use { c -> if (c.moveToFirst()) Callback(c.getLong(0), c.getLong(1), if (c.isNull(2)) 0 else c.getDouble(2).toLong()) else Callback(0, 0, 0) }
    }

    /** Longest stretch without any call inside the archive's covered range. */
    fun longestGap(f: Filter): Gap? {
        val (w, a) = w(f)
        var prev = -1L; var best: Gap? = null
        r.query(SimpleSQLiteQuery("SELECT c.date ${Sql.FROM} WHERE $w ORDER BY c.date", a)).use { c ->
            while (c.moveToNext()) {
                val d = c.getLong(0)
                if (prev > 0 && (best == null || d - prev > best!!.to - best!!.from)) best = Gap(prev, d)
                prev = d
            }
        }
        return best
    }
}
