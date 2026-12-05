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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsNone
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** What needs this phone's attention, newest first under day headers: for now, devices asking to pair. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotificationsScreen(node: Node, incoming: List<PairView>, go: Go) {
    // When each request was first seen, for its time and its day.
    val seenAt = remember { mutableStateMapOf<String, Long>() }
    val now = remember(incoming) { System.currentTimeMillis() }
    LaunchedEffect(incoming) { incoming.forEach { seenAt.getOrPut(it.requestId) { now } } }
    val at = { view: PairView -> seenAt[view.requestId] ?: now }
    val rows = incoming.sortedByDescending(at)
    var answering by remember { mutableStateOf<PairView?>(null) }

    Column(Modifier.fillMaxSize().background(colors.panel)) {
        Header("Notifications", "Pairing, chat history, new devices and your clipboard", back = { go.back() }) {
            if (rows.isNotEmpty()) CountBadge(rows.size, Modifier.padding(end = 12.dp))
        }
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    Icons.Outlined.NotificationsNone, "You’re all caught up",
                    "When a laptop asks to pair, a chat history comes back, or someone copies what you shared, it shows here.",
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
                rows.groupBy { dayLabel(at(it)) }.forEach { (day, views) ->
                    stickyHeader(key = "d$day") {
                        Text(
                            day.uppercase(), Modifier.fillMaxWidth().background(colors.panel).padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, color = colors.muted,
                        )
                    }
                    items(views, key = { it.requestId }) { view -> AlertRow(view, at(view)) { answering = view } }
                }
            }
        }
    }

    answering?.let { view ->
        val close = { answering = null }
        Sheet(onDismiss = close, title = "${view.name} wants to pair", subtitle = if (view.mode == "type") "You'll type the code it shows." else "You'll both check that a code matches.") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(view.name, view.deviceId, 56.dp)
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
}

/** One notification: who, with a small badge for its kind, what happened, when, and an Answer pill when it needs one. */
@Composable
private fun AlertRow(view: PairView, at: Long, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).clip(Squircle(20.dp))
            .background(colors.accent.copy(alpha = 0.07f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Avatar(view.name, view.deviceId, 49.dp)
            Box(
                Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(24.dp).clip(CircleShape).background(colors.panel).padding(2.dp)
                    .clip(CircleShape).background(colors.accentFill),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Link, null, Modifier.size(12.dp), tint = Color.White) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("${view.name} wants to pair", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Pairing · ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))}", fontSize = 13.sp, color = colors.muted)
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
