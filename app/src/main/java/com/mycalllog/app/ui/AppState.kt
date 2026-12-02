package com.mycalllog.app.ui

import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.GroupRow
import kotlinx.coroutines.flow.MutableStateFlow

object Routes {
    const val CALLS = "calls"; const val DASH = "dashboard"; const val STATS = "stats"; const val SETTINGS = "settings"
    const val TIMESHEET = "timesheet/{norm}?draft={draft}"
    fun timesheet(norm: String, draft: Long = 0) = "timesheet/${android.net.Uri.encode(norm)}?draft=$draft"
    const val REPORT = "report"; const val IMPORT = "import"; const val IMPORT_HISTORY = "import_history"
    const val BACKUP = "backup"; const val HEALTH = "health"; const val TAGS = "tags"; const val FILTERS = "filters"
    const val APPEARANCE = "appearance"; const val ACTIONS = "actions"; const val DASH_CFG = "dash_cfg"
    const val SECURITY = "security"; const val WIDGETS = "widgets"; const val ABOUT = "about"; const val DRAFTS = "drafts"
    const val PREFS_LANG = "language"
    val ROOTS = listOf(CALLS, DASH, STATS, SETTINGS)
}

enum class ReportScope(val ar: String) { ALL("كل السجل"), FILTER("المطابق للفلاتر"), SELECTED("المحدد"), NUMBER("رقم واحد") }
enum class ReportKind(val ar: String) {
    FULL("السجل الكامل"), GROUPED("السجل المجمّع"), STATS("الإحصائيات"), COMPARE("المقارنات"), CUSTOM("مخصص")
}

data class ReportRequest(
    val scope: ReportScope = ReportScope.ALL,
    val filter: Filter = Filter(),
    val ids: List<Long> = emptyList(),
    val number: String? = null,
    val kind: ReportKind = ReportKind.FULL,
    val title: String? = null,
)

/** Cross-screen requests (deep links, report scope). */
object AppState {
    val pendingReport = MutableStateFlow(ReportRequest())
    /** Deep link actions for the calls tab: "search", "missed". */
    val callsAction = MutableStateFlow<String?>(null)
    val filterForCalls = MutableStateFlow<Filter?>(null)
    /** A backup/import file opened from outside the app. */
    val pendingImport = MutableStateFlow<android.net.Uri?>(null)
    /** Re-tapping the active tab scrolls it to the top. */
    val scrollTop = MutableStateFlow<String?>(null)
    /** True while the home list is in multi-select mode (hides the bottom bar). */
    val selecting = MutableStateFlow(false)
}

/** Name rule (spec 3): the current name in the phone, verbatim; otherwise the number only. */
object Names {
    fun current(contactName: String?, lastName: String?, contactsAllowed: Boolean): String? =
        if (contactsAllowed) contactName else contactName ?: lastName

    fun row(r: CallRow, contactsAllowed: Boolean) = current(r.contactName, r.lastName, contactsAllowed)
    fun group(g: GroupRow, contactsAllowed: Boolean) = current(g.contactName, g.lastName, contactsAllowed)

    /** Isolates a number so a leading "+" stays on the left inside RTL text. */
    fun ltr(s: String) = "\u2066" + s + "\u2069"

    fun number(raw: String, norm: String) = when {
        norm == "unknown" -> "رقم مخفي"
        raw.isNotBlank() -> raw
        else -> norm
    }
}
