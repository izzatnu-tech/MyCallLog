package com.mycalllog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mycalllog.app.R
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale

/** Sub page: back + title + contextual actions (spec 5). */
@Composable
fun SubScreen(title: String, onBack: () -> Unit, scroll: Boolean = true, actions: @Composable RowScope.() -> Unit = {},
              content: @Composable ColumnScope.() -> Unit) {
    val c = LocalMyLog.current
    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // In RTL the "back" arrow points right.
            IconBtn(R.drawable.ic_arrow_right, "رجوع", c.text, 22.dp, onBack)
            Text(title, style = TypeScale.title.copy(fontSize = TypeScale.title.fontSize * 0.85f), color = c.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            actions()
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(if (scroll) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize(), content = content)
        }
    }
}

/** Root page header: title + optional actions. */
@Composable
fun RootHeader(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    val c = LocalMyLog.current
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = TypeScale.title, color = c.text, modifier = Modifier.weight(1f))
        actions()
    }
}
