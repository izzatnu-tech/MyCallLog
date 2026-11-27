package com.mycalllog.app.data

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Upsert
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface CallDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertIgnore(c: CallEntity): Long

    @Query("SELECT COUNT(*) FROM calls WHERE fingerprint = :fp")
    fun countFingerprint(fp: String): Int

    @Query("SELECT COUNT(*) FROM calls WHERE deviceId = :dev AND sourceId = :sid AND date = :date")
    fun countSource(dev: String, sid: Long, date: Long): Int

    @Query("SELECT COUNT(*) FROM calls WHERE normNumber = :n AND date BETWEEN :a AND :b")
    fun countNear(n: String, a: Long, b: Long): Int

    @Query(
        "UPDATE calls SET simLabel = COALESCE(simLabel, :simLabel), simSlot = COALESCE(simSlot, :simSlot), " +
                "operatorName = COALESCE(operatorName, :op), tech = COALESCE(tech, :tech), " +
                "phoneAccountId = COALESCE(phoneAccountId, :acc), nameAtCall = COALESCE(nameAtCall, :name), " +
                "sourceId = COALESCE(sourceId, :sid), countryCode = COALESCE(countryCode, :cc) WHERE fingerprint = :fp"
    )
    fun fillMissing(fp: String, simLabel: String?, simSlot: Int?, op: String?, tech: String?, acc: String?,
                    name: String?, sid: Long?, cc: Int?): Int

    @Query("SELECT MAX(date) FROM calls WHERE deviceId = :dev AND importSource = 'phone'")
    fun maxPhoneDate(dev: String): Long?

    @Query("SELECT COUNT(*) FROM calls")
    fun count(): Int

    @Query("SELECT COUNT(*) FROM calls")
    fun countFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM calls WHERE suspect = 1")
    fun suspectCount(): Int

    @Query("SELECT MIN(date) FROM calls")
    fun minDate(): Long?

    @Query("SELECT MAX(date) FROM calls")
    fun maxDate(): Long?

    @Query("SELECT DISTINCT normNumber FROM calls")
    fun distinctNumbers(): List<String>

    @Query("SELECT rawNumber FROM calls WHERE normNumber = :n ORDER BY date DESC LIMIT 1")
    fun latestRaw(n: String): String?

    @Query("SELECT * FROM calls WHERE id IN (:ids)")
    fun byIds(ids: List<Long>): List<CallEntity>

    @Query("SELECT * FROM calls ORDER BY id LIMIT :limit OFFSET :offset")
    fun page(limit: Int, offset: Int): List<CallEntity>

    @RawQuery(observedEntities = [CallEntity::class, ContactCache::class, NameHistory::class, CallTag::class, NumberTag::class, TagEntity::class])
    fun pagedCalls(q: SupportSQLiteQuery): PagingSource<Int, CallRow>

    @RawQuery(observedEntities = [CallEntity::class, ContactCache::class, NameHistory::class, CallTag::class, NumberTag::class, TagEntity::class])
    fun pagedGroups(q: SupportSQLiteQuery): PagingSource<Int, GroupRow>

    @RawQuery(observedEntities = [CallEntity::class, ContactCache::class, CallTag::class, NumberTag::class])
    fun calls(q: SupportSQLiteQuery): List<CallRow>

    @RawQuery(observedEntities = [CallEntity::class, ContactCache::class, CallTag::class, NumberTag::class])
    fun groups(q: SupportSQLiteQuery): List<GroupRow>

    @RawQuery(observedEntities = [CallEntity::class, ContactCache::class, NameHistory::class, CallTag::class, NumberTag::class])
    fun dayCountsFlow(q: SupportSQLiteQuery): Flow<List<DayCount>>

    @RawQuery
    fun longValue(q: SupportSQLiteQuery): Long?

    @RawQuery
    fun dayCounts(q: SupportSQLiteQuery): List<DayCount>

    @RawQuery
    fun checkpoint(q: SupportSQLiteQuery): Int

    @Query("SELECT DISTINCT COALESCE(simLabel, CAST(simSlot AS TEXT)) FROM calls WHERE simLabel IS NOT NULL OR simSlot IS NOT NULL")
    fun simKeys(): List<String>

    @Query("SELECT DISTINCT countryCode FROM calls WHERE countryCode IS NOT NULL ORDER BY countryCode")
    fun countryCodes(): List<Int>

    @Query("SELECT DISTINCT deviceId FROM calls")
    fun deviceIds(): List<String>
}

@Dao
interface MetaDao {
    @Upsert
    fun upsertName(n: NameHistory)

    @Query("SELECT * FROM name_history WHERE normNumber = :n AND name = :name")
    fun getName(n: String, name: String): NameHistory?

    @Query("SELECT * FROM name_history WHERE normNumber = :n ORDER BY lastSeen DESC")
    fun names(n: String): List<NameHistory>

    @Query("SELECT * FROM name_history")
    fun allNames(): List<NameHistory>

    @Upsert
    fun upsertContact(c: ContactCache)

    @Query("SELECT * FROM contact_cache WHERE normNumber = :n")
    fun contact(n: String): ContactCache?

    @Query("SELECT * FROM contact_cache")
    fun allContacts(): List<ContactCache>

    @Query("DELETE FROM contact_cache WHERE normNumber = :n")
    fun deleteContact(n: String)

    // tags
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertTag(t: TagEntity): Long

    @Upsert
    fun upsertTag(t: TagEntity)

    @Query("DELETE FROM tags WHERE id = :id")
    fun deleteTagRow(id: Long)

    @Query("DELETE FROM call_tags WHERE tagId = :id")
    fun deleteCallTagsOf(id: Long)

    @Query("DELETE FROM number_tags WHERE tagId = :id")
    fun deleteNumberTagsOf(id: Long)

    @Query("SELECT * FROM tags ORDER BY name")
    fun tagsFlow(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY name")
    fun tags(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun addCallTag(t: CallTag)

    @Query("DELETE FROM call_tags WHERE callId = :callId AND tagId = :tagId")
    fun removeCallTag(callId: Long, tagId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun addNumberTag(t: NumberTag)

    @Query("DELETE FROM number_tags WHERE normNumber = :n AND tagId = :tagId")
    fun removeNumberTag(n: String, tagId: Long)

    @Query("SELECT tagId FROM call_tags WHERE callId = :id")
    fun tagsOfCall(id: Long): List<Long>

    @Query("SELECT tagId FROM number_tags WHERE normNumber = :n")
    fun tagsOfNumber(n: String): List<Long>

    @Query("SELECT * FROM call_tags")
    fun allCallTags(): List<CallTag>

    @Query("SELECT * FROM number_tags")
    fun allNumberTags(): List<NumberTag>

    // saved filters
    @Insert
    fun insertFilter(f: SavedFilter): Long

    @Query("DELETE FROM saved_filters WHERE id = :id")
    fun deleteFilter(id: Long)

    @Query("SELECT * FROM saved_filters ORDER BY name")
    fun filtersFlow(): Flow<List<SavedFilter>>

    @Query("SELECT * FROM saved_filters")
    fun filters(): List<SavedFilter>

    @Upsert
    fun upsertFilter(f: SavedFilter)

    // import history
    @Insert
    fun insertImport(r: ImportRecord): Long

    @Query("SELECT * FROM import_history ORDER BY time DESC")
    fun importsFlow(): Flow<List<ImportRecord>>

    @Query("SELECT * FROM import_history")
    fun imports(): List<ImportRecord>

    @Upsert
    fun upsertImport(r: ImportRecord)

    // drafts
    @Upsert
    fun upsertDraft(d: TimeSheetDraft): Long

    @Query("SELECT * FROM timesheet_drafts ORDER BY updatedAt DESC")
    fun draftsFlow(): Flow<List<TimeSheetDraft>>

    @Query("SELECT * FROM timesheet_drafts")
    fun drafts(): List<TimeSheetDraft>

    @Query("SELECT * FROM timesheet_drafts WHERE id = :id")
    fun draft(id: Long): TimeSheetDraft?

    @Query("DELETE FROM timesheet_drafts WHERE id = :id")
    fun deleteDraft(id: Long)

    // sims / devices
    @Upsert
    fun upsertSim(s: SimSeen)

    @Query("SELECT * FROM sim_seen WHERE accountKey = :k AND label = :l AND operatorName = :o")
    fun sim(k: String, l: String, o: String): SimSeen?

    @Query("SELECT * FROM sim_seen ORDER BY lastSeen DESC")
    fun sims(): List<SimSeen>

    @Upsert
    fun upsertDevice(d: DeviceInfo)

    @Query("SELECT * FROM devices")
    fun devices(): List<DeviceInfo>

    // health
    @Insert
    fun log(e: HealthEvent)

    @Query("SELECT * FROM health_log ORDER BY time DESC LIMIT :n")
    fun recentLog(n: Int): List<HealthEvent>

    @Query("DELETE FROM health_log WHERE time < :before")
    fun trimLog(before: Long)

    // backups
    @Insert
    fun insertBackup(b: BackupRecord)

    @Query("SELECT * FROM backup_log ORDER BY time DESC LIMIT 50")
    fun backupsFlow(): Flow<List<BackupRecord>>

    @Query("SELECT * FROM backup_log ORDER BY time DESC LIMIT 1")
    fun lastBackup(): BackupRecord?
}

/** Shared SQL fragments for list queries. */
object Sql {
    const val ROW_COLS = """
        c.id, c.rawNumber, c.normNumber, c.countryCode, c.nameAtCall, c.type, c.date, c.duration,
        c.simSlot, c.simLabel, c.operatorName, c.tech, c.deviceId, c.suspect,
        cc.name AS contactName, cc.photoUri AS photoUri,
        (SELECT h.name FROM name_history h WHERE h.normNumber = c.normNumber ORDER BY h.lastSeen DESC LIMIT 1) AS lastName,
        (SELECT GROUP_CONCAT(t.tagId) FROM call_tags t WHERE t.callId = c.id) AS tagIds
    """
    const val FROM = " FROM calls c LEFT JOIN contact_cache cc ON cc.normNumber = c.normNumber "

    fun calls(f: Filter, sort: CallSort, extraWhere: String? = null, extraArgs: List<Any> = emptyList()): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        var w = f.where(args)
        if (extraWhere != null) { w = "($w) AND ($extraWhere)"; args.addAll(extraArgs) }
        return SimpleSQLiteQuery("SELECT $ROW_COLS $FROM WHERE $w ORDER BY ${sort.sql}", args.toTypedArray())
    }

    fun groups(f: Filter, sort: GroupSort): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val w = f.where(args)
        val sql = """
            SELECT c.normNumber AS normNumber,
              (SELECT c2.rawNumber FROM calls c2 WHERE c2.normNumber = c.normNumber ORDER BY c2.date DESC LIMIT 1) AS rawNumber,
              COUNT(*) AS cnt, COALESCE(SUM(c.duration),0) AS total,
              SUM(CASE WHEN c.duration IS NULL AND c.type NOT IN (3,5,6) THEN 1 ELSE 0 END) AS unknownDur,
              MAX(c.date) AS lastDate, MIN(c.date) AS firstDate,
              SUM(CASE WHEN c.type IN (1,7) THEN 1 ELSE 0 END) AS nIn,
              SUM(CASE WHEN c.type = 2 THEN 1 ELSE 0 END) AS nOut,
              SUM(CASE WHEN c.type = 3 THEN 1 ELSE 0 END) AS nMissed,
              SUM(CASE WHEN c.type = 5 THEN 1 ELSE 0 END) AS nRejected,
              SUM(CASE WHEN c.type = 6 THEN 1 ELSE 0 END) AS nBlocked,
              SUM(CASE WHEN c.type NOT IN (1,2,3,5,6,7) THEN 1 ELSE 0 END) AS nOther,
              MAX(cc.name) AS contactName, MAX(cc.photoUri) AS photoUri,
              (SELECT h.name FROM name_history h WHERE h.normNumber = c.normNumber ORDER BY h.lastSeen DESC LIMIT 1) AS lastName
            $FROM WHERE $w GROUP BY c.normNumber ORDER BY ${sort.sql}
        """.trimIndent()
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    fun dayCounts(f: Filter): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val w = f.where(args)
        return SimpleSQLiteQuery(
            "SELECT strftime('%Y-%m-%d', c.date/1000, 'unixepoch', 'localtime') AS day, COUNT(*) AS cnt, " +
                    "COALESCE(SUM(c.duration),0) AS total $FROM WHERE $w GROUP BY day", args.toTypedArray()
        )
    }
}
