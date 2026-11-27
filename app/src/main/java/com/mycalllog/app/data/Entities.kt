package com.mycalllog.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One archived call. Never edited or deleted by the app (only enriched with missing,
 * reliably-sourced fields).
 */
@Entity(
    tableName = "calls",
    indices = [
        Index(value = ["normNumber", "date"]),
        Index(value = ["date"]),
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["deviceId", "sourceId"]),
        Index(value = ["type", "date"]),
    ]
)
data class CallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** CallLog._ID on the source device, if known. */
    val sourceId: Long?,
    val deviceId: String,
    val rawNumber: String,
    /** E.164 when it can be parsed safely, otherwise cleaned digits, or "unknown". */
    val normNumber: String,
    val countryCode: Int?,
    /** Name the phone showed at the time of the call (historical name). */
    val nameAtCall: String?,
    val type: Int,
    val date: Long,
    /** Seconds. Null = not available. */
    val duration: Long?,
    val phoneAccountId: String?,
    val simSlot: Int?,
    val simLabel: String?,
    val operatorName: String?,
    /** "VoLTE", "Wi-Fi", "Video" ... when the system reports it. */
    val tech: String?,
    val presentation: Int?,
    val importSource: String,
    val fingerprint: String,
    /** Saved but looks like a possible duplicate: kept and marked for review. */
    val suspect: Boolean = false,
)

@Entity(tableName = "name_history", primaryKeys = ["normNumber", "name"])
data class NameHistory(
    val normNumber: String,
    val name: String,
    val nameNorm: String,
    val firstSeen: Long,
    val lastSeen: Long,
)

/** Current name of the number in the phone's contacts (only for numbers with calls). */
@Entity(tableName = "contact_cache")
data class ContactCache(
    @PrimaryKey val normNumber: String,
    val name: String?,
    val nameNorm: String?,
    val photoUri: String?,
    val lookupUri: String?,
    val updatedAt: Long,
)

@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int,
)

@Entity(tableName = "call_tags", primaryKeys = ["callId", "tagId"], indices = [Index("tagId")])
data class CallTag(val callId: Long, val tagId: Long)

@Entity(tableName = "number_tags", primaryKeys = ["normNumber", "tagId"], indices = [Index("tagId")])
data class NumberTag(val normNumber: String, val tagId: Long)

@Entity(tableName = "saved_filters")
data class SavedFilter(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val json: String,
    val createdAt: Long,
)

@Entity(tableName = "import_history")
data class ImportRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val source: String,
    val fileName: String?,
    val found: Int,
    val added: Int,
    val duplicates: Int,
    val suspect: Int,
    val invalid: Int,
    val status: String,
    val note: String?,
)

@Entity(tableName = "timesheet_drafts")
data class TimeSheetDraft(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val normNumber: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Comma separated call ids that are selected. */
    val selectedIds: String,
    val settingsJson: String,
)

@Entity(tableName = "sim_seen", primaryKeys = ["accountKey", "label", "operatorName"])
data class SimSeen(
    val accountKey: String,
    val slot: Int?,
    val label: String,
    val operatorName: String,
    val lineNumber: String?,
    val firstSeen: Long,
    val lastSeen: Long,
)

@Entity(tableName = "devices")
data class DeviceInfo(
    @PrimaryKey val deviceId: String,
    val label: String,
    val firstSeen: Long,
)

/** Technical log without names or numbers. */
@Entity(tableName = "health_log", indices = [Index("time")])
data class HealthEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val level: String,
    val code: String,
    val message: String,
)

@Entity(tableName = "backup_log")
data class BackupRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val fileName: String,
    val calls: Int,
    val bytes: Long,
    val verified: Boolean,
    val status: String,
    val kind: String,
)

/** Row used by the call lists. */
data class CallRow(
    val id: Long,
    val rawNumber: String,
    val normNumber: String,
    val countryCode: Int?,
    val nameAtCall: String?,
    val type: Int,
    val date: Long,
    val duration: Long?,
    val simSlot: Int?,
    val simLabel: String?,
    val operatorName: String?,
    val tech: String?,
    val deviceId: String,
    val suspect: Boolean,
    val contactName: String?,
    val photoUri: String?,
    val lastName: String?,
    val tagIds: String?,
)

/** Row used by the grouped log. */
data class GroupRow(
    val normNumber: String,
    val rawNumber: String,
    val cnt: Int,
    val total: Long,
    val unknownDur: Int,
    val lastDate: Long,
    val firstDate: Long,
    @ColumnInfo(name = "nIn") val nIn: Int,
    val nOut: Int,
    val nMissed: Int,
    val nRejected: Int,
    val nBlocked: Int,
    val nOther: Int,
    val contactName: String?,
    val photoUri: String?,
    val lastName: String?,
)

data class DayCount(val day: String, val cnt: Int, val total: Long)
