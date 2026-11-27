package com.mycalllog.app.ui.calls

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import androidx.sqlite.db.SimpleSQLiteQuery
import com.mycalllog.app.Prefs
import com.mycalllog.app.archive.Archive
import com.mycalllog.app.archive.ArchiveEngine
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.CallSort
import com.mycalllog.app.data.CallTag
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.GroupRow
import com.mycalllog.app.data.GroupSort
import com.mycalllog.app.data.NumberTag
import com.mycalllog.app.data.SavedFilter
import com.mycalllog.app.data.Sql
import com.mycalllog.app.data.TagEntity
import com.mycalllog.app.ui.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ListItem {
    data class Header(val key: String, val label: String) : ListItem
    data class Call(val row: CallRow) : ListItem
}

data class Totals(val count: Long = 0, val duration: Long = 0, val unknown: Long = 0)

/** "Select all" works on the whole filtered result without loading it. */
data class Selection(val active: Boolean = false, val all: Boolean = false, val ids: Set<Long> = emptySet(), val excluded: Set<Long> = emptySet()) {
    fun isSelected(id: Long) = if (all) id !in excluded else id in ids
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class CallsViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDb.get(app)
    val prefs = Prefs.get(app)

    val filter = MutableStateFlow(Filter())
    val query = MutableStateFlow("")
    val selection = MutableStateFlow(Selection())
    val expanded = MutableStateFlow<Set<String>>(emptySet())
    /** Visual "touch" selection of one row (no details page). */
    val focused = MutableStateFlow<Long?>(null)

    private val effective: Flow<Filter> = combine(filter, query.debounce(150)) { f, q -> f.copy(query = q) }.distinctUntilChanged()

    val calls: Flow<PagingData<ListItem>> = combine(effective, prefs.callSort) { f, s -> f to s }.flatMapLatest { (f, s) ->
        val sort = runCatching { CallSort.valueOf(s) }.getOrDefault(CallSort.NEWEST)
        val byDay = sort == CallSort.NEWEST || sort == CallSort.OLDEST
        Pager(PagingConfig(pageSize = 60, prefetchDistance = 120, enablePlaceholders = false)) {
            db.calls().pagedCalls(Sql.calls(f, sort))
        }.flow.map { pd ->
            val mapped: PagingData<ListItem> = pd.map { ListItem.Call(it) }
            if (!byDay) mapped else mapped.insertSeparators { a: ListItem?, b: ListItem? ->
                val bd = (b as? ListItem.Call)?.row?.date ?: return@insertSeparators null
                val ad = (a as? ListItem.Call)?.row?.date
                val bk = Fmt.dayKey(bd)
                if (ad == null || Fmt.dayKey(ad) != bk) ListItem.Header(bk, Fmt.dayHeader(bd)) else null
            }
        }
    }.cachedIn(viewModelScope)

    val groups: Flow<PagingData<GroupRow>> = combine(effective, prefs.groupSort) { f, s -> f to s }.flatMapLatest { (f, s) ->
        val sort = runCatching { GroupSort.valueOf(s) }.getOrDefault(GroupSort.LAST)
        Pager(PagingConfig(pageSize = 50, enablePlaceholders = false)) { db.calls().pagedGroups(Sql.groups(f, sort)) }.flow
    }.cachedIn(viewModelScope)

    /** Day -> (count, duration) for headers. */
    val dayCounts: StateFlow<Map<String, Pair<Int, Long>>> = effective.flatMapLatest { f ->
        db.calls().dayCountsFlow(Sql.dayCounts(f)).map { l -> l.associate { it.day to (it.cnt to it.total) } }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val totals: StateFlow<Totals> = combine(effective, db.calls().countFlow()) { f, _ -> f }.map { f -> totalsFor(f) }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Totals())

    val groupCount: StateFlow<Long> = combine(effective, db.calls().countFlow()) { f, _ -> f }.map { f ->
        val args = mutableListOf<Any>(); val w = f.where(args)
        db.calls().longValue(SimpleSQLiteQuery("SELECT COUNT(DISTINCT c.normNumber) ${Sql.FROM} WHERE $w", args.toTypedArray())) ?: 0
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val selTotals: StateFlow<Totals> = combine(selection, effective) { s, f -> s to f }.map { (s, f) -> selectionTotals(s, f) }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Totals())

    val tags = db.meta().tagsFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val savedFilters = db.meta().filtersFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val totalArchived = db.calls().countFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun totalsFor(f: Filter): Totals {
        val args = mutableListOf<Any>(); val w = f.where(args)
        val a = args.toTypedArray()
        val cnt = db.calls().longValue(SimpleSQLiteQuery("SELECT COUNT(*) ${Sql.FROM} WHERE $w", a)) ?: 0
        val dur = db.calls().longValue(SimpleSQLiteQuery("SELECT COALESCE(SUM(c.duration),0) ${Sql.FROM} WHERE $w", a)) ?: 0
        val unk = db.calls().longValue(SimpleSQLiteQuery("SELECT COUNT(*) ${Sql.FROM} WHERE $w AND c.duration IS NULL AND c.type NOT IN (3,5,6)", a)) ?: 0
        return Totals(cnt, dur, unk)
    }

    private fun selectionTotals(s: Selection, f: Filter): Totals {
        if (!s.active) return Totals()
        return if (s.all) {
            val t = totalsFor(f)
            if (s.excluded.isEmpty()) t else {
                val ex = db.calls().byIds(s.excluded.toList())
                Totals(t.count - ex.size, t.duration - ex.sumOf { it.duration ?: 0 }, t.unknown)
            }
        } else {
            val l = s.ids.toList().chunked(900).flatMap { db.calls().byIds(it) }
            Totals(l.size.toLong(), l.sumOf { it.duration ?: 0 }, l.count { it.duration == null }.toLong())
        }
    }

    /** Ids of the current selection (resolved against the filter when "all"). */
    suspend fun selectedIds(): List<Long> = withContext(Dispatchers.IO) {
        val s = selection.value
        if (!s.all) s.ids.toList() else {
            val f = filter.value.copy(query = query.value)
            val args = mutableListOf<Any>(); val w = f.where(args)
            val out = ArrayList<Long>()
            db.openHelper.readableDatabase.query(SimpleSQLiteQuery("SELECT c.id ${Sql.FROM} WHERE $w", args.toTypedArray())).use { c ->
                while (c.moveToNext()) { val id = c.getLong(0); if (id !in s.excluded) out += id }
            }
            out
        }
    }

    fun currentFilter() = filter.value.copy(query = query.value)

    // --- grouped expansion ---
    fun toggleExpand(n: String) { expanded.value = expanded.value.let { if (n in it) it - n else it + n } }

    suspend fun callsOf(norm: String, limit: Int): List<CallRow> = withContext(Dispatchers.IO) {
        val q = Sql.calls(currentFilter().copy(numbers = setOf(norm)), CallSort.NEWEST)
        db.calls().calls(SimpleSQLiteQuery(q.sql + " LIMIT $limit", argsOf(currentFilter().copy(numbers = setOf(norm)))))
    }

    suspend fun callsByIds(ids: List<Long>): List<CallRow> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) emptyList() else db.calls().calls(Sql.calls(Filter(ids = ids.toSet()), CallSort.NEWEST))
    }

    private fun argsOf(f: Filter): Array<Any> { val a = mutableListOf<Any>(); f.where(a); return a.toTypedArray() }

    // --- selection ---
    fun startSelection(id: Long? = null) { selection.value = Selection(active = true, ids = setOfNotNull(id)) }
    fun toggle(id: Long) {
        val s = selection.value
        selection.value = if (s.all) s.copy(excluded = if (id in s.excluded) s.excluded - id else s.excluded + id)
        else s.copy(ids = if (id in s.ids) s.ids - id else s.ids + id)
    }
    fun selectAll() { selection.value = Selection(active = true, all = true) }
    fun selectVisible(ids: List<Long>) { selection.value = selection.value.copy(active = true, all = false, ids = selection.value.ids + ids) }
    fun clearSelection() { selection.value = Selection() }

    // --- filters ---
    fun setFilter(f: Filter) { filter.value = f }
    fun resetFilters() { filter.value = Filter() }
    fun saveFilter(name: String) = viewModelScope.launch(Dispatchers.IO) {
        db.meta().insertFilter(SavedFilter(name = name, json = filter.value.toJson(), createdAt = System.currentTimeMillis()))
    }
    fun applySaved(s: SavedFilter) { filter.value = Filter.fromJson(s.json) }
    fun deleteSaved(id: Long) = viewModelScope.launch(Dispatchers.IO) { db.meta().deleteFilter(id) }

    fun setSort(s: String, grouped: Boolean) {
        if (grouped) prefs.setStr(prefs.groupSort, "groupSort", s) else prefs.setStr(prefs.callSort, "callSort", s)
    }
    fun setGrouped(g: Boolean) { prefs.setBool(prefs.grouped, "grouped", g); clearSelection() }

    // --- tags ---
    fun createTag(name: String, color: Int, then: (Long) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val id = db.meta().insertTag(TagEntity(name = name.trim(), color = color))
        withContext(Dispatchers.Main) { if (id > 0) then(id) }
    }
    fun tagCalls(ids: List<Long>, tagId: Long, add: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        ids.forEach { if (add) db.meta().addCallTag(CallTag(it, tagId)) else db.meta().removeCallTag(it, tagId) }
    }
    fun tagNumber(n: String, tagId: Long, add: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        if (add) db.meta().addNumberTag(NumberTag(n, tagId)) else db.meta().removeNumberTag(n, tagId)
    }
    suspend fun tagsOfCall(id: Long) = withContext(Dispatchers.IO) { db.meta().tagsOfCall(id).toSet() }
    suspend fun tagsOfNumber(n: String) = withContext(Dispatchers.IO) { db.meta().tagsOfNumber(n).toSet() }

    fun checkNow() = Archive.now(getApplication(), full = true, delaySec = 0)

    fun contactsAllowed() = ArchiveEngine.hasContacts(getApplication())

    suspend fun simKeys() = withContext(Dispatchers.IO) { db.calls().simKeys() }
    suspend fun countries() = withContext(Dispatchers.IO) { db.calls().countryCodes() }
    suspend fun devices() = withContext(Dispatchers.IO) { db.meta().devices() }
    suspend fun lookupUri(n: String) = withContext(Dispatchers.IO) { db.meta().contact(n)?.lookupUri }
    suspend fun preview(f: Filter) = withContext(Dispatchers.IO) { totalsFor(f) }
}
