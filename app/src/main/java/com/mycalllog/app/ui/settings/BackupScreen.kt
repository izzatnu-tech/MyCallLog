package com.mycalllog.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mycalllog.app.Prefs
import com.mycalllog.app.R
import com.mycalllog.app.backup.BackupManager
import com.mycalllog.app.backup.BackupScheduler
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.ImportRecord
import com.mycalllog.app.ui.Actions
import com.mycalllog.app.ui.AppState
import com.mycalllog.app.ui.BtnKind
import com.mycalllog.app.ui.Card
import com.mycalllog.app.ui.Divider
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.MyLogButton
import com.mycalllog.app.ui.MyLogFilterChip
import com.mycalllog.app.ui.MyLogProgress
import com.mycalllog.app.ui.MyLogSettingRow
import com.mycalllog.app.ui.SectionTitle
import com.mycalllog.app.ui.SubScreen
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale
import com.mycalllog.app.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val p = Prefs.get(ctx)
    val scope = rememberCoroutineScope()
    var configured by remember { mutableStateOf(BackupManager.isConfigured(ctx)) }
    var setupDialog by remember { mutableStateOf(false) }
    var changeDialog by remember { mutableStateOf(false) }
    var recoveryShown by remember { mutableStateOf<String?>(null) }
    var tree by remember { mutableStateOf(p.backupTree) }
    var freq by remember { mutableStateOf(p.backupFreq) }
    var keep by remember { mutableStateOf(p.backupKeep) }
    var wifi by remember { mutableStateOf(p.backupWifi) }
    var charging by remember { mutableStateOf(p.backupCharging) }
    var busy by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val log by remember { AppDb.get(ctx).meta().backupsFlow() }.collectAsState(emptyList())

    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            p.backupTree = uri.toString(); tree = p.backupTree; BackupScheduler.reschedule(ctx)
        }
    }
    val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            busy = "جارٍ إنشاء النسخة…"
            msg = withContext(Dispatchers.IO) {
                runCatching {
                    val n = ctx.contentResolver.openOutputStream(uri, "w")!!.use { BackupManager.write(ctx, it, "FULL") }
                    val v = ctx.contentResolver.openInputStream(uri)!!.use { BackupManager.read(ctx, it, null, apply = false) }
                    AppDb.get(ctx).meta().insertBackup(com.mycalllog.app.data.BackupRecord(time = System.currentTimeMillis(),
                        fileName = uri.lastPathSegment ?: "manual", calls = n, bytes = 0, verified = v.calls == n, status = if (v.calls == n) "OK" else "VERIFY_FAIL", kind = "FULL"))
                    if (v.calls == n) "تم حفظ النسخة ($n مكالمة) والتحقق منها" else "تم الحفظ لكن فشل التحقق"
                }.getOrElse { "فشل: ${it.message}" }
            }
            busy = null
        }
    }
    val pickRestore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) restoreUri = uri }
    val pending by AppState.pendingImport.collectAsState()
    LaunchedEffect(pending) { pending?.let { restoreUri = it; AppState.pendingImport.value = null } }

    fun save() {
        p.backupFreq = freq; p.backupKeep = keep; p.backupWifi = wifi; p.backupCharging = charging
        BackupScheduler.reschedule(ctx)
    }

    SubScreen("النسخ الاحتياطي والاستعادة", onBack) {
        if (!configured) {
            Card(Modifier.padding(16.dp)) {
                Text("النسخ مشفرة بكلمة مرور (AES-256-GCM). ستحصل على مفتاح استرداد يُعرض مرة واحدة.", style = TypeScale.body, color = c.text)
                Text("فقدان كلمة المرور ومفتاح الاسترداد معاً يعني فقدان الوصول إلى النسخ نهائياً.", style = TypeScale.small, color = c.warning)
                Spacer(Modifier.height(12.dp))
                MyLogButton("إعداد كلمة المرور", icon = R.drawable.ic_key_round) { setupDialog = true }
            }
        } else {
            SectionTitle("الوجهة والجدولة")
            MyLogSettingRow("مجلد النسخ التلقائي", if (tree.isEmpty()) "لم يُختر — اختر مجلداً محلياً أو USB" else Uri.parse(tree).lastPathSegment ?: tree, R.drawable.ic_folder_open) { pickTree.launch(null) }
            if (tree.isNotEmpty()) {
                SectionTitle("التكرار")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("DAILY" to "يومي", "WEEKLY" to "أسبوعي", "MONTHLY" to "شهري", "OFF" to "متوقف").forEach { (k, l) -> MyLogFilterChip(l, freq == k) { freq = k; save() } }
                }
                SectionTitle("عدد النسخ الكاملة المحتفظ بها")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3L, 7L, 14L, 30L, 0L).forEach { k -> MyLogFilterChip(if (k == 0L) "الكل" else "$k", keep == k) { keep = k; save() } }
                }
                MyLogSettingRow("عبر Wi-Fi فقط", null, checked = wifi, onCheckedChange = { wifi = it; save() })
                MyLogSettingRow("أثناء الشحن فقط", null, checked = charging, onCheckedChange = { charging = it; save() })
                Text("نسخة كاملة مستقلة أسبوعياً، وتزايدية بينها. لا تُحذف نسخة قديمة إلا بعد التحقق من نسخة أحدث.", style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.height(8.dp))
                MyLogButton("نسخ الآن إلى المجلد", Modifier.padding(horizontal = 16.dp), icon = R.drawable.ic_database_backup) {
                    scope.launch { busy = "جارٍ النسخ والتحقق…"; msg = withContext(Dispatchers.IO) { BackupManager.runToFolder(ctx, forceFull = true).message }; busy = null; Widgets.updateAll(ctx) }
                }
            }
            Spacer(Modifier.height(8.dp))
            MyLogSettingRow("حفظ نسخة في…", "مثل Google Drive أو OneDrive عبر منتقي الملفات", R.drawable.ic_cloud_upload) { saveAs.launch(BackupManager.fileName("FULL")) }
            MyLogSettingRow("تغيير كلمة المرور", null, R.drawable.ic_key_round) { changeDialog = true }
        }
        Divider()
        SectionTitle("الاستعادة (دمج دون حذف)")
        MyLogSettingRow("استعادة من ملف .mylog", "تُدمج المكالمات مع منع التكرار", R.drawable.ic_rotate_ccw) { pickRestore.launch(arrayOf("*/*")) }
        busy?.let { MyLogProgress(null, it) }
        msg?.let { Text(it, style = TypeScale.body, color = c.text, modifier = Modifier.padding(16.dp)) }
        if (log.isNotEmpty()) {
            SectionTitle("سجل النسخ")
            log.take(15).forEach { b ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text("${Fmt.dateTime(b.time)} · ${if (b.kind == "INCR") "تزايدية" else "كاملة"} · ${b.calls} مكالمة", style = TypeScale.small, color = c.text)
                    Text(if (b.verified) "تم التحقق" else b.status, style = TypeScale.small, color = if (b.verified) c.success else c.error)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (setupDialog) PasswordDialog("كلمة مرور النسخ", confirm = true, onDismiss = { setupDialog = false }) { pw ->
        scope.launch {
            val rec = withContext(Dispatchers.IO) { BackupManager.setup(ctx, pw) }
            configured = true; setupDialog = false; recoveryShown = rec
        }
    }
    if (changeDialog) PasswordDialog("كلمة المرور الحالية أو مفتاح الاسترداد", confirm = false, newToo = true, onDismiss = { changeDialog = false }) { combined ->
        val (old, new) = combined.split("\u0000")
        scope.launch {
            msg = withContext(Dispatchers.IO) { runCatching { BackupManager.changePassword(ctx, old, new); "تم تغيير كلمة المرور" }.getOrElse { it.message } }
            changeDialog = false
        }
    }
    recoveryShown?.let { rec ->
        AlertDialog(onDismissRequest = {}, containerColor = c.background, shape = RoundedCornerShape(12.dp),
            title = { Text("مفتاح الاسترداد", style = TypeScale.name) },
            text = {
                Column {
                    Text("احفظه في مكان آمن. لن يُعرض مرة أخرى.", style = TypeScale.body, color = c.warning)
                    Spacer(Modifier.height(12.dp))
                    Text(rec, style = TypeScale.duration, color = c.text)
                }
            },
            confirmButton = { TextButton({ recoveryShown = null }) { Text("حفظته", color = c.gold) } },
            dismissButton = { TextButton({ Actions.copy(ctx, "recovery", rec) }) { Text("نسخ", color = c.gold) } })
    }
    restoreUri?.let { uri ->
        var secret by remember(uri) { mutableStateOf("") }
        var prefs by remember(uri) { mutableStateOf(false) }
        var progress by remember(uri) { mutableStateOf<Int?>(null) }
        var err by remember(uri) { mutableStateOf<String?>(null) }
        AlertDialog(onDismissRequest = { if (progress == null) restoreUri = null }, containerColor = c.background,
            title = { Text("استعادة نسخة", style = TypeScale.name) },
            text = {
                Column {
                    Text("الاستعادة دمج فقط: لا يُحذف شيء، والمكرر يُتجاوز.", style = TypeScale.small, color = c.secondary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(secret, { secret = it }, label = { Text("كلمة المرور أو مفتاح الاسترداد") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    MyLogSettingRow("استعادة التفضيلات أيضاً", null, checked = prefs, onCheckedChange = { prefs = it })
                    progress?.let { Text("تمت معالجة $it مكالمة…", style = TypeScale.small, color = c.secondary) }
                    err?.let { Text(it, style = TypeScale.small, color = c.error) }
                }
            },
            confirmButton = {
                TextButton({
                    progress = 0; err = null
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                // 1) verify whole file first, 2) then merge
                                ctx.contentResolver.openInputStream(uri)!!.use { BackupManager.read(ctx, it, secret, apply = false) }
                                ctx.contentResolver.openInputStream(uri)!!.use { BackupManager.read(ctx, it, secret, apply = true, restorePrefs = prefs) { n -> progress = n } }
                            }
                        }
                        res.onSuccess { r ->
                            withContext(Dispatchers.IO) {
                                AppDb.get(ctx).meta().insertImport(ImportRecord(time = System.currentTimeMillis(), source = "mylog_backup", fileName = uri.lastPathSegment,
                                    found = r.calls, added = r.added, duplicates = r.duplicates, suspect = r.suspect, invalid = 0, status = "OK", note = r.kind))
                            }
                            msg = "تمت الاستعادة: ${r.calls} في الملف، أُضيف ${r.added}، مكرر ${r.duplicates}" + if (r.suspect > 0) "، مشكوك ${r.suspect}" else ""
                            restoreUri = null; Widgets.updateAll(ctx)
                        }.onFailure { err = it.message ?: "فشلت الاستعادة"; progress = null }
                    }
                }, enabled = secret.isNotBlank() && progress == null) { Text("استعادة", color = c.gold) }
            },
            dismissButton = { if (progress == null) TextButton({ restoreUri = null }) { Text("إلغاء", color = c.secondary) } })
    }
}

@Composable
fun PasswordDialog(title: String, confirm: Boolean, newToo: Boolean = false, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    val c = LocalMyLog.current
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    val valid = if (newToo) a.isNotBlank() && b.length >= 8 else a.length >= 8 && (!confirm || a == b)
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.background, title = { Text(title, style = TypeScale.name) },
        text = {
            Column {
                OutlinedTextField(a, { a = it }, label = { Text(if (newToo) "الحالية" else "كلمة المرور (8 أحرف على الأقل)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                if (confirm || newToo) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(b, { b = it }, label = { Text(if (newToo) "الجديدة (8 أحرف على الأقل)" else "تأكيد") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                }
                if (confirm && b.isNotEmpty() && a != b) Text("غير متطابقة", style = TypeScale.small, color = c.error)
            }
        },
        confirmButton = { TextButton({ onOk(if (newToo) a + "\u0000" + b else a) }, enabled = valid) { Text("حفظ", color = c.gold) } },
        dismissButton = { TextButton(onDismiss) { Text("إلغاء", color = c.secondary) } })
}
