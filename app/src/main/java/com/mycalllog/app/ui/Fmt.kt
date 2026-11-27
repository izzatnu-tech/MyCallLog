package com.mycalllog.app.ui

import com.mycalllog.app.data.TypeGroup
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Fmt {
    const val NA = "غير متاح"

    /** mm:ss or hh:mm:ss; missed/rejected/blocked "—"; unknown "غير متاح". */
    fun callDuration(type: Int, sec: Long?): String {
        val g = TypeGroup.of(type)
        if (g == TypeGroup.MISSED || g == TypeGroup.REJECTED || g == TypeGroup.BLOCKED) return "—"
        if (sec == null) return NA
        return clock(sec)
    }

    fun clock(sec: Long): String {
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(Locale.US, h, m, s) else "%02d:%02d".format(Locale.US, m, s)
    }

    fun hms(sec: Long): String = "%02d:%02d:%02d".format(Locale.US, sec / 3600, (sec % 3600) / 60, sec % 60)

    /** Human total, e.g. "3س 05د". */
    fun total(sec: Long): String {
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return when {
            h > 0 -> "${h}س ${"%02d".format(Locale.US, m)}د"
            m > 0 -> "${m}د ${"%02d".format(Locale.US, s)}ث"
            else -> "${s}ث"
        }
    }

    fun decimalHours(sec: Long) = "%.2f".format(Locale.US, sec / 3600.0)

    private val sym = DateFormatSymbols(Locale("ar")).apply { amPmStrings = arrayOf("ص", "م") }
    private fun fmt(p: String) = SimpleDateFormat(p, Locale.US).apply {
        dateFormatSymbols = DateFormatSymbols(Locale.US).apply { amPmStrings = arrayOf("ص", "م") }
    }
    private val tf = fmt("h:mm a")
    private val df = fmt("yyyy/MM/dd")
    private val dtf = fmt("yyyy/MM/dd  h:mm a")
    private val dayName = SimpleDateFormat("EEEE", Locale("ar"))
    private val monthF = SimpleDateFormat("MMMM yyyy", Locale("ar"))

    @Synchronized fun time(ms: Long): String = tf.format(Date(ms))
    @Synchronized fun date(ms: Long): String = df.format(Date(ms))
    @Synchronized fun dateTime(ms: Long): String = dtf.format(Date(ms))
    @Synchronized fun weekday(ms: Long): String = dayName.format(Date(ms))
    @Synchronized fun month(ms: Long): String = monthF.format(Date(ms)).let { Fmt.latinDigits(it) }

    fun latinDigits(s: String) = com.mycalllog.app.data.Normalize.asciiDigits(s)

    fun dayKey(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

    fun dayHeader(ms: Long): String {
        val c = Calendar.getInstance()
        val today = dayKey(c.timeInMillis)
        c.add(Calendar.DAY_OF_MONTH, -1)
        val yest = dayKey(c.timeInMillis)
        return when (dayKey(ms)) {
            today -> "اليوم"
            yest -> "أمس"
            else -> latinDigits(weekday(ms)) + " · " + date(ms)
        }
    }

    fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
}
