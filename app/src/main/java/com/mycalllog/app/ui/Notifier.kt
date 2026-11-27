package com.mycalllog.app.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mycalllog.app.R

/** Notifications only for problems the user can act on (never per call). */
object Notifier {
    private const val CH = "problems"

    fun problem(ctx: Context, title: String, text: String, link: String) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "مشكلات تحتاج تدخلك", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, link.hashCode(), Intent(Intent.ACTION_VIEW, Uri.parse(link), ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_shield_alert).setContentTitle(title)
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(pi).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(link.hashCode(), n) }
    }
}

/** System actions: never call or send automatically. */
object Actions {
    fun dial(ctx: Context, number: String) {
        if (number.isBlank()) return toast(ctx, "الرقم غير متاح")
        runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun whatsapp(ctx: Context, e164: String) {
        val d = e164.filter { it.isDigit() }
        if (!e164.startsWith("+") || d.length < 8) return toast(ctx, "يلزم رقم دولي كامل لفتح WhatsApp")
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$d")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { toast(ctx, "WhatsApp غير مثبت") }
    }

    fun openContact(ctx: Context, lookupUri: String?, number: String) {
        val i = if (lookupUri != null) Intent(Intent.ACTION_VIEW, Uri.parse(lookupUri))
        else Intent(ContactsContract.Intents.SHOW_OR_CREATE_CONTACT, Uri.parse("tel:" + Uri.encode(number)))
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun addContact(ctx: Context, number: String) {
        val i = Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
            .putExtra(ContactsContract.Intents.Insert.PHONE, number)
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun copy(ctx: Context, label: String, text: String) {
        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
        if (android.os.Build.VERSION.SDK_INT < 33) toast(ctx, "تم النسخ")
    }

    fun share(ctx: Context, text: String) {
        runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun shareFile(ctx: Context, uri: Uri, mime: String) {
        runCatching {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun toast(ctx: Context, s: String) { Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show() }
}
