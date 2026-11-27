package com.mycalllog.app.ui.calls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.StatsRepo
import com.mycalllog.app.data.Summary
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.MyLogProgress
import com.mycalllog.app.ui.MyLogStatCard
import com.mycalllog.app.ui.stats.TypeBars
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Quick statistics for a number or a selection (spec 4.3 optional number stats). */
@Composable
fun StatsSheet(title: String, filter: Filter, onDismiss: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    var s by remember { mutableStateOf<Summary?>(null) }
    LaunchedEffect(filter) { s = withContext(Dispatchers.IO) { StatsRepo(ctx).summary(filter) } }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.background, shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(title, style = TypeScale.name, color = c.text)
            Spacer(Modifier.height(12.dp))
            val x = s
            if (x == null) MyLogProgress(null) else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MyLogStatCard("عدد المكالمات", "${x.count}", Modifier.weight(1f))
                    MyLogStatCard("إجمالي المدة", Fmt.hms(x.total), Modifier.weight(1f), sub = if (x.unknownDur > 0) "${x.unknownDur} مدة غير متاحة" else null)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MyLogStatCard("متوسط المجابة", Fmt.clock(x.avgAnswered), Modifier.weight(1f))
                    MyLogStatCard("الأطول", Fmt.clock(x.longest), Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                TypeBars(listOf(TypeGroup.IN to x.nIn, TypeGroup.OUT to x.nOut, TypeGroup.MISSED to x.nMissed,
                    TypeGroup.REJECTED to x.nRejected, TypeGroup.BLOCKED to x.nBlocked, TypeGroup.OTHER to x.nOther))
                Spacer(Modifier.height(12.dp))
                if (x.count > 0) {
                    Text("أول مكالمة مؤرشفة: ${Fmt.dateTime(x.first)}", style = TypeScale.small, color = c.secondary)
                    Text("آخر مكالمة مؤرشفة: ${Fmt.dateTime(x.last)}", style = TypeScale.small, color = c.secondary)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
