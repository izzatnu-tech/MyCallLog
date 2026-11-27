package com.mycalllog.app

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

enum class ThemeMode(val ar: String) { SYSTEM("حسب النظام"), LIGHT("فاتح"), DARK("داكن"), AMOLED("أسود AMOLED") }
enum class Density(val ar: String, val rowDp: Int, val photoDp: Int) {
    COMPACT("مضغوط", 64, 32), BALANCED("متوازن", 80, 40), COMFORTABLE("مريح", 96, 48)
}
enum class SwipeAction(val ar: String) {
    CALL("اتصال"), WHATSAPP("WhatsApp"), TIMESHEET("Time Sheet"), STATS("إحصائيات الرقم"),
    COPY("نسخ الرقم"), TAG("تصنيف"), NONE("معطّل")
}
enum class FontScale(val ar: String, val factor: Float) { SMALL("صغير", 0.92f), NORMAL("عادي", 1f), LARGE("كبير", 1.12f) }

/** Persistent preferences. UI-relevant ones are exposed as StateFlows. */
class Prefs private constructor(ctx: Context) {
    val sp: SharedPreferences = ctx.getSharedPreferences("mylog", Context.MODE_PRIVATE)

    private fun <E : Enum<E>> enumFlow(key: String, def: E, values: Array<E>): MutableStateFlow<E> =
        MutableStateFlow(sp.getString(key, null)?.let { n -> values.firstOrNull { it.name == n } } ?: def)

    val theme = enumFlow("theme", ThemeMode.SYSTEM, ThemeMode.values())
    val density = enumFlow("density", Density.BALANCED, Density.values())
    val fontScale = enumFlow("fontScale", FontScale.NORMAL, FontScale.values())
    val swipeRight = enumFlow("swipeRight", SwipeAction.CALL, SwipeAction.values())
    val swipeLeft = enumFlow("swipeLeft", SwipeAction.WHATSAPP, SwipeAction.values())
    val haptics = MutableStateFlow(sp.getBoolean("haptics", true))
    val reduceMotion = MutableStateFlow(sp.getBoolean("reduceMotion", false))
    val grouped = MutableStateFlow(sp.getBoolean("grouped", false))
    val callSort = MutableStateFlow(sp.getString("callSort", "NEWEST")!!)
    val groupSort = MutableStateFlow(sp.getString("groupSort", "LAST")!!)
    val dashCards = MutableStateFlow(sp.getString("dashCards", DEFAULT_CARDS)!!)
    val dashPeriod = MutableStateFlow(sp.getString("dashPeriod", "TODAY")!!)
    val appLock = MutableStateFlow(sp.getBoolean("appLock", false))
    val secureScreen = MutableStateFlow(sp.getBoolean("secureScreen", false))
    val widgetHide = MutableStateFlow(sp.getBoolean("widgetHide", false))
    val reportLang = MutableStateFlow(sp.getString("reportLang", "ar")!!)

    fun <E : Enum<E>> set(flow: MutableStateFlow<E>, key: String, v: E) { flow.value = v; sp.edit().putString(key, v.name).apply() }
    fun setBool(flow: MutableStateFlow<Boolean>, key: String, v: Boolean) { flow.value = v; sp.edit().putBoolean(key, v).apply() }
    fun setStr(flow: MutableStateFlow<String>, key: String, v: String) { flow.value = v; sp.edit().putString(key, v).apply() }

    // ---- engine state (not UI flows) ----
    var lastSuccess: Long by LongPref("eng.lastSuccess")
    var lastFailure: Long by LongPref("eng.lastFailure")
    var failures: Long by LongPref("eng.failures")
    var lastFullCheck: Long by LongPref("eng.lastFull")
    var lastFullFound: Long by LongPref("eng.lastFullFound")
    var lastFullAdded: Long by LongPref("eng.lastFullAdded")
    var lastContactsRefresh: Long by LongPref("eng.lastContacts")
    var installTime: Long by LongPref("eng.install")
    var lastError: String by StrPref("eng.lastError")
    var legacyDone: Boolean by BoolPref("legacy.done")
    var legacyNote: String by StrPref("legacy.note")
    var onboarded: Boolean by BoolPref("onboarded")
    var initialImportDone: Boolean by BoolPref("initialImport")

    // ---- backup ----
    var backupTree: String by StrPref("bk.tree")
    var backupFreq: String by StrPref("bk.freq", "DAILY")
    var backupKeep: Long by LongPref("bk.keep", 7)
    var backupWifi: Boolean by BoolPref("bk.wifi")
    var backupCharging: Boolean by BoolPref("bk.charging")
    var backupSecret: String by StrPref("bk.secret") // password encrypted with Android Keystore
    var backupLast: Long by LongPref("bk.last")
    var backupLastStatus: String by StrPref("bk.lastStatus")
    var backupFull: Long by LongPref("bk.lastFull")

    private inner class LongPref(val k: String, val def: Long = 0) {
        operator fun getValue(t: Any, p: kotlin.reflect.KProperty<*>) = sp.getLong(k, def)
        operator fun setValue(t: Any, p: kotlin.reflect.KProperty<*>, v: Long) = sp.edit().putLong(k, v).apply()
    }
    private inner class StrPref(val k: String, val def: String = "") {
        operator fun getValue(t: Any, p: kotlin.reflect.KProperty<*>) = sp.getString(k, def) ?: def
        operator fun setValue(t: Any, p: kotlin.reflect.KProperty<*>, v: String) = sp.edit().putString(k, v).apply()
    }
    private inner class BoolPref(val k: String, val def: Boolean = false) {
        operator fun getValue(t: Any, p: kotlin.reflect.KProperty<*>) = sp.getBoolean(k, def)
        operator fun setValue(t: Any, p: kotlin.reflect.KProperty<*>, v: Boolean) = sp.edit().putBoolean(k, v).apply()
    }

    fun resetCustomization() {
        set(theme, "theme", ThemeMode.SYSTEM); set(density, "density", Density.BALANCED)
        set(fontScale, "fontScale", FontScale.NORMAL)
        set(swipeRight, "swipeRight", SwipeAction.CALL); set(swipeLeft, "swipeLeft", SwipeAction.WHATSAPP)
        setBool(haptics, "haptics", true); setBool(reduceMotion, "reduceMotion", false)
        setStr(dashCards, "dashCards", DEFAULT_CARDS); setStr(dashPeriod, "dashPeriod", "TODAY")
    }

    companion object {
        const val DEFAULT_CARDS = "HEALTH,KPI,TYPES,ACTIVITY,RECENT"
        @Volatile private var inst: Prefs? = null
        fun get(ctx: Context): Prefs = inst ?: synchronized(this) { inst ?: Prefs(ctx.applicationContext).also { inst = it } }
    }
}

