package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView
import io.github.engineerdilnawaz.landrop.core.Paired
import io.github.engineerdilnawaz.landrop.core.pairChatId
import kotlinx.coroutines.launch

/** Every kind of notification the laptops have; the two requests wait for an answer. */
private enum class Kind { PairRequest, HistoryRequest, HistoryAllowed, HistoryDeclined, HistoryRestored, HistorySent, ClipCopied, ClipUnshared, Joined }

private enum class Filter(val label: String) { All("All"), Requests("Requests"), Clipboard("Clipboard"), History("History"), Devices("Devices") }

private val Kind.filter get() = when (this) {
    Kind.PairRequest, Kind.HistoryRequest -> Filter.Requests
    Kind.ClipCopied, Kind.ClipUnshared -> Filter.Clipboard
    Kind.Joined -> Filter.Devices
    else -> Filter.History
}
private val Kind.isRequest get() = filter == Filter.Requests

/**
 * One notification. [source] is the live request behind it (a PairView or a HistoryAsk) when it needs an answer;
 * [total] is how many messages a history request covers.
 */
private data class Note(
    val key: String, val kind: Kind, val deviceId: String, val name: String, val at: Long,
    val excerpt: String? = null, val total: Int? = null, val source: Any? = null, val fresh: Boolean = true,
)

/** What happened, after the device's name. */
private fun Note.what(): String = when (kind) {
    Kind.PairRequest -> "wants to pair with this phone"
    Kind.HistoryRequest -> "asks for your chat history"
    Kind.HistoryAllowed -> "is sending your chat history"
    Kind.HistoryDeclined -> "declined to send your chat history"
    Kind.HistoryRestored -> "sent your chat history back. It's all here"
    Kind.HistorySent -> "has your chat history now"
    Kind.ClipCopied -> "copied what you shared"
    Kind.ClipUnshared -> "stopped sharing a clipboard entry"
    Kind.Joined -> "joined LANDrop on this Wi-Fi"
}

private fun Kind.label() = when (filter) {
    Filter.Clipboard -> "Clipboard"
    Filter.Devices -> "New device"
    else -> if (this == Kind.PairRequest) "Pairing" else "Chat history"
}

@Composable
private fun Kind.icon(): ImageVector = when (this) {
    Kind.PairRequest -> Ico.Link
    Kind.ClipCopied -> Ico.Copy
    Kind.ClipUnshared -> Ico.Clipboard
    Kind.Joined -> Ico.Wifi
    Kind.HistoryDeclined -> Ico.Close
    Kind.HistoryRestored, Kind.HistorySent -> Ico.Tick
    else -> Ico.History
}

/** A colour per area, so a glance tells pairing, history, clipboard and devices apart. White on each is 4.5:1 or more. */
@Composable
private fun Kind.tint(): Color = when (filter) {
    Filter.Clipboard -> Color(0xFFB45309)
    Filter.Devices -> Color(0xFF15803D)
    Filter.History, Filter.All -> if (this == Kind.HistoryDeclined) colors.danger else Color(0xFF7C3AED)
    Filter.Requests -> if (this == Kind.PairRequest) colors.accentFill else Color(0xFF7C3AED)
}

/**
 * What needs this phone's attention. Requests sit on top as cards you answer in place; everything else follows,
 * newest first under day headers, with a filter per area.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotificationsScreen(node: Node, incoming: List<PairView>, asks: List<Paired.HistoryAsk>, go: Go) {
    val toaster = LocalToaster.current
    // When each pairing request was first seen, for its time; a history request knows when it came.
    val seenAt = remember { mutableStateMapOf<String, Long>() }
    val now = remember(incoming) { System.currentTimeMillis() }
    LaunchedEffect(incoming) { incoming.forEach { seenAt.getOrPut(it.requestId) { now } } }

    val paired = query(node, emptyList()) { node.store.paired() }
    val read = remember { mutableStateListOf<String>() }
    var filter by remember { mutableStateOf(Filter.All) }

    val live = incoming.map { Note(it.requestId, Kind.PairRequest, it.deviceId, it.name, seenAt[it.requestId] ?: now, source = it) } +
        asks.map { Note(it.requestId, Kind.HistoryRequest, it.deviceId, it.name, it.at, total = it.total, source = it) }
    val all = live.map { if (it.key in read) it.copy(fresh = false) else it }.sortedByDescending { it.at }
    val requests = all.filter { it.kind.isRequest }
    val rest = all.filter { !it.kind.isRequest }
    val shown = if (filter == Filter.All) all else all.filter { it.kind.filter == filter }
    val newCount = rest.count { it.fresh }

    fun answer(note: Note, allow: Boolean) {
        when (val s = note.source) {
            is PairView -> node.scope.launch { node.pairing.allow(s.requestId, allow) }
            is Paired.HistoryAsk -> node.paired.answerHistory(s.deviceId, s.requestId, allow)
            else -> {}
        }
    }
    fun open(note: Note) {
        read.add(note.key)
        when (note.kind.filter) {
            Filter.Clipboard -> { go.back(); go.tab(Tab.Clipboard) }
            Filter.Devices -> { go.back(); go.tab(Tab.Devices) }
            else -> if (paired.any { it.id == note.deviceId }) go.chat(pairChatId(note.deviceId))
        }
    }

    Column(Modifier.fillMaxSize().background(colors.panel)) {
        val summary = listOfNotNull(
            requests.size.takeIf { it > 0 }?.let { "$it to answer" },
            newCount.takeIf { it > 0 }?.let { "$it new" },
        ).joinToString(" · ").ifEmpty { null }
        Header("Notifications", summary, back = { go.back() }) {
            if (newCount > 0) TextAction("Mark all read") { read.addAll(rest.map { it.key }) }
        }
        // The filter chips slide away as the list scrolls down and come straight back on any scroll up.
        HidingBarList(Modifier.weight(1f), bar = {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (f in Filter.entries) FilterChip(f.label, filter == f, if (f == Filter.Requests) requests.size else null) { filter = f }
            }
        }) {
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when (filter) {
                    Filter.All -> EmptyState(EmptyKind.Unread, "You’re all caught up", "When a device asks to pair, sends your chat history back, or copies what you shared, it shows here.")
                    Filter.Requests -> EmptyState(EmptyKind.Unread, "Nothing to answer", "Pairing and chat history requests wait here for your Allow.")
                    Filter.Clipboard -> EmptyState(EmptyKind.Clipboard, "No clipboard news", "You’ll see here when someone copies or stops sharing a clip.")
                    Filter.History -> EmptyState(EmptyKind.Files, "No chat history news", "Asking for your earlier messages, and how it went, shows here.")
                    Filter.Devices -> EmptyState(EmptyKind.Devices, "No new devices", "When a laptop or phone joins LANDrop on this Wi-Fi, it shows here.")
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
                val asking = shown.filter { it.kind.isRequest }
                if (asking.isNotEmpty()) {
                    item(key = "asking") { DayLabel("Needs your answer") }
                    items(asking, key = { it.key }) { note -> RequestCard(note, Modifier.animateItem(), { answer(note, false) }) { answer(note, true) } }
                }
                shown.filter { !it.kind.isRequest }.groupBy { dayLabel(it.at) }.forEach { (day, notes) ->
                    stickyHeader(key = "d$day") { DayLabel(day) }
                    itemsIndexed(notes, key = { _, it -> it.key }) { i, note ->
                        Column(Modifier.animateItem()) {
                            NoteRow(note, Modifier) { open(note) }
                            // A hairline from where the words start, between rows of a day but not after its last.
                            if (i < notes.lastIndex) Box(Modifier.fillMaxWidth().padding(start = 84.dp, end = 16.dp).height(1.dp).background(colors.divider))
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun DayLabel(text: String) = Text(
    text, Modifier.fillMaxWidth().background(colors.panel).padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.muted,
)

/** A face with the kind's small badge in a disc of the panel's colour, so it reads on any face without a border. */
@Composable
private fun BadgedFace(note: Note, size: Int) {
    Box {
        Avatar(note.name, note.deviceId, size.dp, deviceId = note.deviceId)
        Box(
            Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(24.dp).clip(CircleShape).background(colors.panel).padding(2.dp)
                .clip(CircleShape).background(note.kind.tint()),
            contentAlignment = Alignment.Center,
        ) { Icon(note.kind.icon(), null, Modifier.size(12.dp), tint = Color.White) }
    }
}

/** When, close up: "Just now", "12 min ago", "3 h ago" today; the clock time on earlier days. */
private fun noteTime(at: Long) = if (dayLabel(at) == "Today") ago(at) else clockTime(at)

/** A request, answered right here: who and what on top, Decline and Allow side by side beneath. */
@Composable
private fun RequestCard(note: Note, modifier: Modifier, onDecline: () -> Unit, onAllow: () -> Unit) {
    val hint = when (val s = note.source) {
        is PairView -> if (s.mode == "type") "You’ll type the code it shows" else "You’ll both check a code matches"
        else -> if (note.kind == Kind.PairRequest) "You’ll both check a code matches"
        else "${if (note.total == 1) "1 message" else "${note.total ?: 0} messages"} · only this chat"
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(Squircle(24.dp)).background(colors.field).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BadgedFace(note, 52)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(note.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(note.what(), fontSize = 14.sp, color = colors.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text("$hint · ${noteTime(note.at)}", fontSize = 12.5.sp, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(44.dp).clip(Pill).background(colors.panel).clickable(onClick = onDecline), contentAlignment = Alignment.Center) {
                Text("Decline", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
            }
            Box(Modifier.weight(1f).height(44.dp).clip(Pill).background(colors.accentFill).clickable(onClick = onAllow), contentAlignment = Alignment.Center) {
                Text("Allow", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

/** Anything else: the face, the name in bold leading what happened, a quote of the clip when there is one, then when. */
@Composable
private fun NoteRow(note: Note, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        BadgedFace(note, 48)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = if (note.fresh) FontWeight.Bold else FontWeight.SemiBold)) { append(note.name) }
                    append(" ")
                    append(note.what())
                },
                fontSize = 14.5.sp, lineHeight = 20.sp, color = if (note.fresh) colors.foreground else colors.muted,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (note.excerpt != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "“${note.excerpt}”", Modifier.clip(Squircle(14.dp)).background(colors.field).padding(horizontal = 12.dp, vertical = 8.dp),
                    fontSize = 13.5.sp, color = colors.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text("${note.kind.label()} · ${noteTime(note.at)}", fontSize = 12.5.sp, color = colors.muted)
        }
        // The new dot keeps its place on every row, so a row doesn't shift when it's read.
        Box(Modifier.padding(start = 12.dp, top = 20.dp).size(9.dp).clip(CircleShape).background(if (note.fresh) colors.accentFill else Color.Transparent))
    }
}

