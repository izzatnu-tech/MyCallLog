package com.mycalllog.app.ui.calls

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mycalllog.app.R
import com.mycalllog.app.archive.HealthState
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.home.D
import com.mycalllog.app.ui.home.glass
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.Plex

/** Floating glass card explaining the archive shield state (ok / warning / stopped). */
@Composable
fun ShieldCard(health: HealthState, onDetails: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val (icon, col, title, sub, btn) = when (health) {
        HealthState.OK -> Five(R.drawable.ic_shield_check, D.Shield, "السجل محمي", "يحفظ التطبيق مكالماتك تلقائياً. آخر مزامنة قبل لحظات.", "حسناً")
        HealthState.WARN -> Five(R.drawable.ic_shield_alert, D.Amber, "الحفظ قد يتوقف", "وضع توفير البطارية قد يمنع التطبيق من حفظ المكالمات في الخلفية.", "فتح إعدادات البطارية")
        HealthState.STOPPED -> Five(R.drawable.ic_shield_x, D.Red, "الحفظ متوقف", "صلاحية سجل المكالمات مغلقة، لا يتم حفظ المكالمات الجديدة.", "فتح الإعدادات")
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(horizontal = 30.dp).fillMaxWidth().glass(RoundedCornerShape(28.dp), 18).background(Color(0x66FFFFFF))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(top = 22.dp).size(68.dp).clip(CircleShape).background(col.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) { LIcon(icon, col, 36.dp) }
                Text(title, fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp, start = 20.dp, end = 20.dp))
                Text(sub, fontFamily = Plex, fontSize = 14.sp, color = c.secondary, textAlign = TextAlign.Center, lineHeight = 24.sp, modifier = Modifier.padding(top = 6.dp, start = 20.dp, end = 20.dp))
                Box(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp).fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp))
                    .background(if (health == HealthState.OK) D.Fill else col)
                    .clickable {
                        try {
                            when (health) {
                                HealthState.OK -> {}
                                HealthState.WARN -> ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                HealthState.STOPPED -> ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        } catch (_: Exception) {}
                        onDismiss()
                    }, contentAlignment = Alignment.Center) {
                    Text(btn, fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, color = if (health == HealthState.OK) c.text else Color.White)
                }
                Text("تفاصيل الأرشفة", fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = c.gold,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp).clip(RoundedCornerShape(16.dp)).clickable { onDismiss(); onDetails() }.padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }
    }
}

private data class Five(val a: Int, val b: Color, val c: String, val d: String, val e: String)
