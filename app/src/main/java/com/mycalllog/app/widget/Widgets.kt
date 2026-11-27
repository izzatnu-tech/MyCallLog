package com.mycalllog.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.sqlite.db.SimpleSQLiteQuery
import com.mycalllog.app.Prefs
import com.mycalllog.app.R
import com.mycalllog.app.archive.Health
import com.mycalllog.app.archive.HealthState
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.CallSort
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.Period
import com.mycalllog.app.data.PeriodKind
import com.mycalllog.app.data.Sql
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.MainActivity

/**
 * Home-screen widgets. Updated after each archive run (no permanent service).
 * Privacy: when "hide in widgets" or app lock is on, names and numbers are not shown.
 */
object Widgets {

    fun updateAll(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        listOf(RecentWidget::class.java, TodayWidget::class.java, HealthWidget::class.java, QuickWidget::class.java, CounterWidget::class.java)
            .forEach { cls ->
                val ids = m.getAppWidgetIds(ComponentName(ctx, cls))
                if (ids.isNotEmpty()) ctx.sendBroadcast(Intent(ctx, cls).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
            }
    }

    fun hidden(ctx: Context): Boolean { val p = Prefs.get(ctx); return p.widgetHide.value || p.appLock.value }

    fun open(ctx: Context, link: String, req: Int): PendingIntent =
        PendingIntent.getActivity(ctx, req, Intent(Intent.ACTION_VIEW, Uri.parse(link), ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Follows the app theme (dark = dark widget). */
    fun dark(ctx: Context): Boolean {
        val t = Prefs.get(ctx).theme.value
        return when (t) {
            com.mycalllog.app.ThemeMode.DARK, com.mycalllog.app.ThemeMode.AMOLED -> true
            com.mycalllog.app.ThemeMode.LIGHT -> false
            else -> (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun style(ctx: Context, v: RemoteViews, texts: List<Int>, subTexts: List<Int> = emptyList()) {
        val d = dark(ctx)
        val amoled = Prefs.get(ctx).theme.value == com.mycalllog.app.ThemeMode.AMOLED
        v.setInt(R.id.root, "setBackgroundResource", when { amoled -> R.drawable.widget_bg_black; d -> R.drawable.widget_bg_dark; else -> R.drawable.widget_bg })
        texts.forEach { v.setTextColor(it, if (d) Color.parseColor("#F5F5F5") else Color.parseColor("#191B1E")) }
        subTexts.forEach { v.setTextColor(it, if (d) Color.parseColor("#A5A8AE") else Color.parseColor("#656970")) }
    }

    fun typeIcon(type: Int) = when (TypeGroup.of(type)) {
        TypeGroup.IN -> R.drawable.ic_arrow_down_left_ok
        TypeGroup.OUT -> R.drawable.ic_arrow_up_right_blue
        TypeGroup.MISSED -> R.drawable.ic_phone_missed_err
        TypeGroup.REJECTED -> R.drawable.ic_phone_off_warn
        TypeGroup.BLOCKED -> R.drawable.ic_ban_grey
        TypeGroup.OTHER -> R.drawable.ic_circle_help_grey
    }
}

class RecentWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_recent)
            Widgets.style(ctx, v, listOf(R.id.title))
            val svc = Intent(ctx, RecentWidgetService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
            v.setRemoteAdapter(R.id.list, svc)
            v.setEmptyView(R.id.list, R.id.empty)
            v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, "mylog://calls", 10))
            v.setPendingIntentTemplate(R.id.list, Widgets.open(ctx, "mylog://calls", 11))
            m.updateAppWidget(id, v)
            m.notifyAppWidgetViewDataChanged(id, R.id.list)
        }
    }
}

class RecentWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : RemoteViewsFactory {
        var rows: List<CallRow> = emptyList()
        override fun onCreate() {}
        override fun onDataSetChanged() {
            rows = try {
                val q = Sql.calls(Filter(), CallSort.NEWEST)
                AppDb.get(applicationContext).calls().calls(SimpleSQLiteQuery(q.sql + " LIMIT 12", Array(q.argCount) { null }))
            } catch (_: Exception) { emptyList() }
        }
        override fun onDestroy() {}
        override fun getCount() = rows.size
        override fun getViewAt(i: Int): RemoteViews {
            val r = rows[i]
            val v = RemoteViews(packageName, R.layout.widget_recent_item)
            val hide = Widgets.hidden(applicationContext)
            val name = if (hide) "••••" else r.contactName ?: r.rawNumber.ifBlank { "رقم مخفي" }
            v.setTextViewText(R.id.name, name)
            v.setTextViewText(R.id.time, Fmt.dayHeader(r.date) + " · " + Fmt.time(r.date))
            v.setTextViewText(R.id.dur, Fmt.callDuration(r.type, r.duration))
            v.setImageViewResource(R.id.icon, Widgets.typeIcon(r.type))
            val d = Widgets.dark(applicationContext)
            v.setTextColor(R.id.name, if (d) Color.parseColor("#F5F5F5") else Color.parseColor("#191B1E"))
            v.setTextColor(R.id.dur, if (d) Color.parseColor("#F5F5F5") else Color.parseColor("#191B1E"))
            v.setOnClickFillInIntent(R.id.item, Intent())
            return v
        }
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(i: Int) = rows[i].id
        override fun hasStableIds() = true
    }
}

class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Thread {
            try {
                val f = Filter(period = Period(PeriodKind.TODAY))
                val args = mutableListOf<Any>()
                val w = f.where(args)
                val db = AppDb.get(ctx).calls()
                val cnt = db.longValue(SimpleSQLiteQuery("SELECT COUNT(*) ${Sql.FROM} WHERE $w", args.toTypedArray())) ?: 0
                val tot = db.longValue(SimpleSQLiteQuery("SELECT COALESCE(SUM(c.duration),0) ${Sql.FROM} WHERE $w", args.toTypedArray())) ?: 0
                val mis = db.longValue(SimpleSQLiteQuery("SELECT COUNT(*) ${Sql.FROM} WHERE $w AND c.type = 3", args.toTypedArray())) ?: 0
                for (id in ids) {
                    val v = RemoteViews(ctx.packageName, R.layout.widget_today)
                    Widgets.style(ctx, v, listOf(R.id.v1, R.id.v2), listOf(R.id.title, R.id.l1, R.id.l2, R.id.l3))
                    v.setTextViewText(R.id.v1, cnt.toString())
                    v.setTextViewText(R.id.v2, Fmt.total(tot))
                    v.setTextViewText(R.id.v3, mis.toString())
                    v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, "mylog://dashboard", 20))
                    m.updateAppWidget(id, v)
                }
            } finally { pending.finish() }
        }.start()
    }
}

class HealthWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Thread {
            try {
                val s = Health.quick(ctx)
                val count = try { AppDb.get(ctx).calls().count() } catch (_: Exception) { 0 }
                for (id in ids) {
                    val v = RemoteViews(ctx.packageName, R.layout.widget_health)
                    Widgets.style(ctx, v, listOf(R.id.text), listOf(R.id.count))
                    v.setImageViewResource(R.id.icon, when (s) {
                        HealthState.OK -> R.drawable.ic_shield_check_ok; HealthState.WARN -> R.drawable.ic_shield_alert_warn
                        HealthState.STOPPED -> R.drawable.ic_shield_x_err })
                    v.setTextViewText(R.id.text, when (s) {
                        HealthState.OK -> "الأرشفة تعمل"; HealthState.WARN -> "الأرشفة تحتاج انتباه"; HealthState.STOPPED -> "الأرشفة متوقفة" })
                    v.setTextViewText(R.id.count, "$count")
                    v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, "mylog://health", 30))
                    m.updateAppWidget(id, v)
                }
            } finally { pending.finish() }
        }.start()
    }
}

class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_quick)
            Widgets.style(ctx, v, listOf(R.id.b1_text, R.id.b2_text, R.id.b3_text, R.id.b4_text))
            v.setOnClickPendingIntent(R.id.b1, Widgets.open(ctx, "mylog://search", 41))
            v.setOnClickPendingIntent(R.id.b2, Widgets.open(ctx, "mylog://missed", 42))
            v.setOnClickPendingIntent(R.id.b3, Widgets.open(ctx, "mylog://stats", 43))
            v.setOnClickPendingIntent(R.id.b4, Widgets.open(ctx, "mylog://backup", 44))
            m.updateAppWidget(id, v)
        }
    }
}

class CounterWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Thread {
            try {
                val count = try { AppDb.get(ctx).calls().count() } catch (_: Exception) { 0 }
                for (id in ids) {
                    val v = RemoteViews(ctx.packageName, R.layout.widget_counter)
                    Widgets.style(ctx, v, listOf(R.id.count), listOf(R.id.label))
                    v.setTextViewText(R.id.count, "%,d".format(java.util.Locale.US, count))
                    v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, "mylog://calls", 50))
                    m.updateAppWidget(id, v)
                }
            } finally { pending.finish() }
        }.start()
    }
}
