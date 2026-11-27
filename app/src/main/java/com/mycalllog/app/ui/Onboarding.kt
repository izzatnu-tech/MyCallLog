package com.mycalllog.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mycalllog.app.R
import com.mycalllog.app.archive.ArchiveEngine
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale

/** First run: why each permission is needed. Only call-log access is mandatory. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    var callLog by remember { mutableStateOf(ArchiveEngine.hasCallLog(ctx)) }
    var contacts by remember { mutableStateOf(ArchiveEngine.hasContacts(ctx)) }
    var notif by remember { mutableStateOf(Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    var battery by remember { mutableStateOf((ctx.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)) }

    val reqCall = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        callLog = ArchiveEngine.hasCallLog(ctx)
    }
    val reqContacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { contacts = it }
    val reqNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notif = it }
    val reqBattery = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        battery = (ctx.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    }

    Column(Modifier.fillMaxSize().background(c.background).verticalScroll(rememberScrollState()).padding(20.dp)) {
        Spacer(Modifier.height(24.dp))
        Image(painterResource(R.drawable.logo_mark), null, Modifier.size(72.dp).align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(16.dp))
        Text("سجلّي", style = TypeScale.title, color = c.text, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text("أرشيف مكالماتك الدائم. ما بنحذف شي منو، حتى لو الهاتف مسح سجله.", style = TypeScale.body, color = c.secondary,
            modifier = Modifier.padding(vertical = 12.dp))
        Text("كل شي بيضل على جهازك. التطبيق ما بيرسل بياناتك لأي جهة.", style = TypeScale.body, color = c.secondary)
        Spacer(Modifier.height(20.dp))

        Step("قراءة سجل المكالمات", "ضرورية: منها بنحفظ المكالمات ومدتها.", callLog, true) {
            reqCall.launch(arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_PHONE_STATE))
        }
        Step("جهات الاتصال", "اختيارية: لعرض أسماء الأرقام المحفوظة. بدونها بتظهر الأرقام بس.", contacts, false) {
            reqContacts.launch(Manifest.permission.READ_CONTACTS)
        }
        Step("الإشعارات", "اختيارية: لتنبيهك إذا توقف الحفظ.", notif, false) {
            if (Build.VERSION.SDK_INT >= 33) reqNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        Step("استثناء توفير البطارية", "اختياري: بيخلّي الحفظ بالخلفية أكثر ثباتاً على سامسونج.", battery, false) {
            runCatching {
                reqBattery.launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
            }
        }
        Spacer(Modifier.height(20.dp))
        MyLogButton("ابدأ", enabled = callLog, modifier = Modifier.fillMaxWidth(), onClick = onDone)
        if (!callLog) Text("لازم تسمح بقراءة سجل المكالمات عشان يشتغل التطبيق.", style = TypeScale.label, color = c.warning, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Step(title: String, body: String, done: Boolean, required: Boolean, onClick: () -> Unit) {
    val c = LocalMyLog.current
    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title + if (required) " *" else "", style = TypeScale.label, color = c.text)
                Text(body, style = TypeScale.body, color = c.secondary)
            }
            if (done) LIcon(R.drawable.ic_circle_check, c.success, 24.dp)
            else MyLogButton("سماح", kind = BtnKind.SECONDARY, onClick = onClick)
        }
    }
}
