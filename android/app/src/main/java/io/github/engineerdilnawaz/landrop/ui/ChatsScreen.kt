package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.engineerdilnawaz.landrop.core.Message
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView
import io.github.engineerdilnawaz.landrop.core.PairedDevice
import io.github.engineerdilnawaz.landrop.core.pairChatId
import kotlinx.coroutines.launch

private data class ChatRow(val device: PairedDevice, val last: Message?, val unread: Int, val theyRead: Long)

private enum class ChatFilter(val label: String) { All("All"), Unread("Unread"), Private("Private"), Groups("Groups") }

/** At most this many chats stay pinned at the top, as on the laptop. */
private const val MAX_PINS = 2

/** Every paired chat, pinned first then newest; search and filters on top, requests to pair above them all. */
@Composable
fun ChatsScreen(node: Node, incoming: List<PairView>, go: Go, modifier: Modifier) {
    val rows = query(node, null as List<ChatRow>?) {
        val last = node.store.lastMessages()
        node.store.paired().map { d ->
            val chatId = pairChatId(d.id)
            ChatRow(d, last[chatId], node.store.unread(chatId), node.store.readUpTo(chatId, d.id))
        }
    }
    val pins = query(node, emptyList()) { node.store.list("pinned_chats") }
    val heard by node.discovery.heard.collectAsStateWithLifecycle()
    val typing by node.paired.typing.collectAsStateWithLifecycle()
    val toaster = LocalToaster.current
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ChatFilter.All) }
    var starting by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<ChatRow?>(null) }
    var deleting by remember { mutableStateOf<ChatRow?>(null) }

    val q = search.trim().lowercase()
    // Searching looks through every message; a chat found by its words shows the newest one that matched.
    val found = query(node, emptyMap<String, Message>(), q) { if (q.isEmpty()) emptyMap() else node.store.newestMatches(q) }
    val shown = rows.orEmpty()
        .mapNotNull { row ->
            val hit = found[pairChatId(row.device.id)]
            when {
                q.isEmpty() || row.device.name.lowercase().contains(q) -> row
                hit != null -> row.copy(last = hit)
                else -> null
            }
        }
        .filter { when (filter) { ChatFilter.Unread -> it.unread > 0; ChatFilter.Groups -> false; else -> true } }
        // Newest message first; a chat with nothing said yet counts from when it was paired.
        .sortedByDescending { it.last?.createdAt ?: it.device.pairedAt }
    val pinned = shown.filter { pairChatId(it.device.id) in pins }.sortedBy { pins.indexOf(pairChatId(it.device.id)) }
    val rest = shown.filter { pairChatId(it.device.id) !in pins }
    val unreadChats = rows.orEmpty().count { it.unread > 0 }

    fun togglePin(chatId: String) {
        val now = pins.toMutableList()
        if (chatId in now) now.remove(chatId)
        else if (now.size >= MAX_PINS) return toaster.show("You can pin up to 2 chats. Unpin one first.", alert = true)
        else now.add(0, chatId)
        node.scope.launch { node.store.setList("pinned_chats", now) }
    }

    Column(modifier.fillMaxSize().background(colors.panel)) {
        HomeHeader(node, go) {
            IconButton(onClick = { starting = true }) { Icon(Ico.NewChat, "New chat or group", tint = colors.foreground) }
        }
        // Search and the filter chips slide away as the list scrolls down and come straight back on any scroll up.
        HidingBarList(Modifier.weight(1f), bar = {
            SearchField(search, { search = it }, "Search chats and messages", Modifier.padding(horizontal = 16.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (f in ChatFilter.entries) FilterChip(f.label, filter == f, if (f == ChatFilter.Unread) unreadChats else null) { filter = f }
            }
        }) {
            val list = androidx.compose.foundation.lazy.rememberLazyListState()
            ToTopOnRetap(go, Tab.Chats) { list.animateScrollToItem(0) }
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = BarSpace)) {
                items(incoming, key = { it.requestId }) { IncomingCard(node, it) }
                if (rows != null && rows.isEmpty() && filter == ChatFilter.All && q.isEmpty()) {
                    item {
                        EmptyState(
                            EmptyKind.Private, "No chats yet",
                            "Pair with a laptop or phone running LANDrop on this Wi-Fi. Your chat with it stays here, even when it's away.",
                            "Find devices",
                        ) { go.tab(Tab.Devices) }
                    }
                } else if (rows != null && shown.isEmpty()) {
                    item {
                        when {
                            q.isNotEmpty() -> EmptyState(EmptyKind.Search, "No chats found", "Nothing matches “$search”. Try a different name or word.")
                            filter == ChatFilter.Unread -> EmptyState(EmptyKind.Unread, "You’re all caught up", "There are no unread chats right now.")
                            filter == ChatFilter.Groups -> EmptyState(EmptyKind.Groups, "No groups yet", "Put a few devices together and chat with just them.", "New group") { go.newGroup() }
                            else -> EmptyState(EmptyKind.Private, "No private chats yet", "Pick a device to message it directly. Only the two of you see it.", "Start a chat") {
                                go.tab(Tab.Devices)
                            }
                        }
                    }
                }
                if (pinned.isNotEmpty()) item { Section("Pinned", top = 0.dp) }
                itemsIndexed(pinned, key = { _, it -> "p" + it.device.id }) { i, row ->
                    ChatListRow(row, heard.containsKey(row.device.id), pairChatId(row.device.id) in typing, pinned = true, i < pinned.lastIndex, { go.chat(pairChatId(row.device.id)) }) { actionsFor = row }
                }
                if (pinned.isNotEmpty() && rest.isNotEmpty()) item { Section("All chats", top = 12.dp) }
                itemsIndexed(rest, key = { _, it -> it.device.id }) { i, row ->
                    ChatListRow(row, heard.containsKey(row.device.id), pairChatId(row.device.id) in typing, pinned = false, i < rest.lastIndex, { go.chat(pairChatId(row.device.id)) }) { actionsFor = row }
                }
            }
        }
    }

    actionsFor?.let { row ->
        val chatId = pairChatId(row.device.id)
        val isPinned = chatId in pins
        Sheet(onDismiss = { actionsFor = null }, title = row.device.name) {
            SheetItem(if (isPinned) "Unpin from top" else "Pin to top", Ico.Pin) { actionsFor = null; togglePin(chatId) }
            SheetItem("Delete chat", Ico.Trash, danger = true) { actionsFor = null; deleting = row }
            SheetItem("Cancel", Ico.Close) { actionsFor = null }
        }
    }
    deleting?.let { row ->
        val name = row.device.name
        Sheet(onDismiss = { deleting = null }, title = "Delete chat with $name?", subtitle = "All messages are removed from this device. $name keeps their copy.") {
            SheetButtons("Delete chat", danger = true, onCancel = { deleting = null }) {
                deleting = null
                node.scope.launch { node.store.clearChat(pairChatId(row.device.id)) }
            }
        }
    }
    // New: a chat with one device (pick it in Devices) or a group of several.
    if (starting) Sheet({ starting = false }) {
        SheetItem("New chat", Ico.Chats, hint = "Message one device directly") { starting = false; go.tab(Tab.Devices) }
        SheetItem("New group", Ico.People, hint = "Put a few devices together") { starting = false; go.newGroup() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatListRow(row: ChatRow, here: Boolean, typing: Boolean, pinned: Boolean, divider: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    // Between rows, a hairline from under the name to the edge, like the clipboard's.
    Column {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(Squircle(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() })
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnlineAvatar(row.device.name, row.device.face ?: row.device.id, row.device.id, here)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The name takes all the room the time leaves; it's cut only when it doesn't fit.
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(row.device.name, fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (!row.device.unpaired) Text(if (here) " · Here" else " · Away", fontSize = 12.sp, color = if (here) colors.accent else colors.muted, maxLines = 1)
                }
                row.last?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(listTime(it.createdAt), fontSize = 12.sp, fontWeight = if (row.unread > 0) FontWeight.Medium else FontWeight.Normal, color = if (row.unread > 0) colors.accent else colors.muted)
                }
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val last = row.last
                // Ticks go with your last message only; "Unpaired" stands alone, after its own mark.
                if (row.device.unpaired && !typing) {
                    Icon(Ico.LinkOff, null, Modifier.size(15.dp), tint = colors.muted)
                    Spacer(Modifier.width(4.dp))
                } else if (!typing && last?.senderId == "self") {
                    val read = row.theyRead >= last.createdAt
                    Icon(
                        when { read || last.delivered -> Ico.Ticks; else -> Ico.Clock },
                        null, Modifier.size(16.dp), tint = if (read) colors.tick else colors.muted.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    when {
                        typing -> "typing…"
                        row.device.unpaired -> "Unpaired"
                        else -> last?.text ?: "No messages yet"
                    },
                    fontSize = 13.5.sp,
                    color = if (typing) colors.accent else colors.muted,
                    fontWeight = if (typing) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (pinned) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Ico.Pin, "Pinned", Modifier.size(16.dp), tint = colors.muted)
                }
                if (row.unread > 0) {
                    Spacer(Modifier.width(6.dp))
                    CountBadge(row.unread)
                }
            }
        }
    }
    if (divider) Box(Modifier.fillMaxWidth().padding(start = 82.dp, end = 20.dp).height(1.dp).background(colors.divider))
    }
}

/** Someone asks to pair: Allow or Decline, right where it's seen. */
@Composable
fun IncomingCard(node: Node, view: PairView) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(Squircle(24.dp)).background(colors.chipOn).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(view.name, view.deviceId, 44.dp, deviceId = view.deviceId)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${view.name} wants to pair", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                Text(if (view.mode == "type") "You'll type the code it shows" else "You'll both check a code", fontSize = 13.sp, color = colors.chipOnInk)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).height(44.dp).clip(Pill).background(colors.panel.copy(alpha = 0.7f))
                    .clickable { node.scope.launch { node.pairing.allow(view.requestId, false) } },
                contentAlignment = Alignment.Center,
            ) { Text("Decline", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.foreground) }
            Box(
                Modifier.weight(1f).height(44.dp).clip(Pill).background(colors.accentFill)
                    .clickable { node.scope.launch { node.pairing.allow(view.requestId, true) } },
                contentAlignment = Alignment.Center,
            ) { Text("Allow", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
        }
    }
}
