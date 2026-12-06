package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView
import io.github.engineerdilnawaz.landrop.core.Paired
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** What needs this phone's attention, newest first under day headers: devices asking to pair, or for your chat history. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotificationsScreen(node: Node, incoming: List<PairView>, asks: List<Paired.HistoryAsk>, go: Go) {
    // When each pairing request was first seen, for its time and its day; a history request knows when it came.
    val seenAt = remember { mutableStateMapOf<String, Long>() }
    val now = remember(incoming) { System.currentTimeMillis() }
    LaunchedEffect(incoming) { incoming.forEach { seenAt.getOrPut(it.requestId) { now } } }
    val at = { row: Any -> if (row is Paired.HistoryAsk) row.at else seenAt[(row as PairView).requestId] ?: now }
    val rows = (incoming + asks).sortedByDescending(at)
    var answering by remember { mutableStateOf<PairView?>(null) }
    var answeringHistory by remember { mutableStateOf<Paired.HistoryAsk?>(null) }

    Column(Modifier.fillMaxSize().background(colors.panel)) {
        Header("Notifications", "Pairing, chat history, new devices and your clipboard", back = { go.back() }) {
            if (rows.isNotEmpty()) CountBadge(rows.size, Modifier.padding(end = 12.dp))
        }
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    Ico.Bell, "You’re all caught up",
                    "When a laptop asks to pair, a chat history comes back, or someone copies what you shared, it shows here.",
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
                rows.groupBy { dayLabel(at(it)) }.forEach { (day, alerts) ->
                    stickyHeader(key = "d$day") {
                        Text(
                            day.uppercase(), Modifier.fillMaxWidth().background(colors.panel).padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, color = colors.muted,
                        )
                    }
                    items(alerts, key = { if (it is PairView) it.requestId else (it as Paired.HistoryAsk).requestId }) { row ->
                        if (row is PairView) AlertRow(row.deviceId, row.name, Ico.Link, "wants to pair", "Pairing", at(row)) { answering = row }
                        else (row as Paired.HistoryAsk).let { ask ->
                            AlertRow(ask.deviceId, ask.name, Ico.History, "asks for your chat history", "Chat history", ask.at) { answeringHistory = ask }
                        }
                    }
                }
            }
        }
    }

    answering?.let { view ->
        val close = { answering = null }
        Sheet(onDismiss = close, title = "${view.name} wants to pair", subtitle = if (view.mode == "type") "You'll type the code it shows." else "You'll both check that a code matches.") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(view.name, view.deviceId, 56.dp, deviceId = view.deviceId)
                Spacer(Modifier.width(14.dp))
                Text("Once paired, only this phone and ${view.name} can read your chat.", fontSize = 14.sp, color = colors.muted)
            }
            SheetButtons("Allow", cancel = "Decline", onCancel = {
                close()
                node.scope.launch { node.pairing.allow(view.requestId, false) }
            }) {
                close()
                node.scope.launch { node.pairing.allow(view.requestId, true) }
            }
        }
    }
    answeringHistory?.let { ask ->
        val close = { answeringHistory = null }
        Sheet(onDismiss = close, title = "${ask.name} asks for your chat history", subtitle = "${if (ask.total == 1) "1 message" else "${ask.total} messages"}. Only this one chat is sent.") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(ask.name, ask.deviceId, 56.dp, deviceId = ask.deviceId)
                Spacer(Modifier.width(14.dp))
                Text("Only messages go: this phone doesn't send files with a history yet.", fontSize = 14.sp, color = colors.muted)
            }
            SheetButtons("Allow", cancel = "Decline", onCancel = {
                close()
                node.paired.answerHistory(ask.deviceId, ask.requestId, false)
            }) {
                close()
                node.paired.answerHistory(ask.deviceId, ask.requestId, true)
            }
        }
    }
}

/** One notification: who, with a small badge for its kind, what happened, when, and an Answer pill when it needs one. */
@Composable
private fun AlertRow(deviceId: String, name: String, badge: ImageVector, what: String, kind: String, at: Long, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).clip(Squircle(20.dp))
            .background(colors.accent.copy(alpha = 0.07f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Avatar(name, deviceId, 49.dp, deviceId = deviceId)
            Box(
                Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(24.dp).clip(CircleShape).background(colors.panel).padding(2.dp)
                    .clip(CircleShape).background(colors.accentFill),
                contentAlignment = Alignment.Center,
            ) { Icon(badge, null, Modifier.size(12.dp), tint = Color.White) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            // The name on a line of its own, so a long one is cut rather than wrapping into what it wants.
            Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(what, fontSize = 14.sp, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$kind · ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))}", fontSize = 13.sp, color = colors.muted)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(10.dp).clip(CircleShape).background(colors.accent))
        Spacer(Modifier.width(8.dp))
        Text(
            "Answer", Modifier.clip(Pill).background(colors.accentFill).padding(horizontal = 14.dp, vertical = 7.dp),
            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}
