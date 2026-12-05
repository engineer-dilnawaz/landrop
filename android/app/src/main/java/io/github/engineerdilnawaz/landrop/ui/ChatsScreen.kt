package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.engineerdilnawaz.landrop.core.Message
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView
import io.github.engineerdilnawaz.landrop.core.PairedDevice
import io.github.engineerdilnawaz.landrop.core.pairChatId
import kotlinx.coroutines.launch

private data class ChatRow(val device: PairedDevice, val last: Message?, val unread: Int, val theyRead: Long)

/** Every paired device's chat, newest first; requests to pair wait at the top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(node: Node, incoming: List<PairView>, go: Go, modifier: Modifier) {
    val openChat = go::chat
    val findDevices = { go.tab(Tab.Devices) }
    val rows = query(node, null as List<ChatRow>?) {
        val last = node.store.lastMessages()
        node.store.paired().map { d ->
            val chatId = pairChatId(d.id)
            ChatRow(d, last[chatId], node.store.unread(chatId), node.store.readUpTo(chatId, d.id))
        }.sortedByDescending { it.last?.createdAt ?: 0 }
    }
    val heard by node.discovery.heard.collectAsStateWithLifecycle()
    val typing by node.paired.typing.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Column(modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        LargeTopAppBar(
            title = { Text("Chats", fontWeight = FontWeight.SemiBold) },
            scrollBehavior = scroll,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.panel, scrolledContainerColor = colors.panel),
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(incoming, key = { it.requestId }) { IncomingCard(node, it) }
            if (rows != null && rows.isEmpty()) item { NoChats(findDevices) }
            items(rows.orEmpty(), key = { it.device.id }) { row ->
                val chatId = pairChatId(row.device.id)
                ChatListRow(row, here = heard.containsKey(row.device.id), typing = chatId in typing) { openChat(chatId) }
            }
        }
    }
}

@Composable
private fun ChatListRow(row: ChatRow, here: Boolean, typing: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Avatar(row.device.name, row.device.face ?: row.device.id, 52.dp)
            // Here now: a green dot on its circle, ringed in the panel colour so it reads as a dot.
            if (here) Box(Modifier.align(Alignment.BottomEnd).size(15.dp).clip(CircleShape).background(colors.panel).padding(2.5.dp).clip(CircleShape).background(colors.accent))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.device.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                row.last?.let {
                    Text(shortTime(it.createdAt), style = MaterialTheme.typography.labelSmall, color = if (row.unread > 0) colors.accent else colors.muted)
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val last = row.last
                if (!typing && last?.senderId == "self") {
                    val read = row.theyRead >= last.createdAt
                    Icon(
                        when { read -> Icons.Outlined.DoneAll; last.delivered -> Icons.Outlined.Done; else -> Icons.Outlined.Schedule },
                        null, Modifier.size(16.dp), tint = if (read) colors.tick else colors.muted,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    when {
                        typing -> "typing…"
                        row.device.unpaired -> "Unpaired"
                        else -> last?.text ?: "Paired. Say hello 👋"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (typing) colors.accent else colors.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (row.unread > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.clip(CircleShape).background(colors.accentFill).padding(horizontal = 7.dp, vertical = 2.dp)) {
                        Text("${row.unread}", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun NoChats(findDevices: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(colors.chipOn), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Outlined.Chat, null, Modifier.size(40.dp), tint = colors.chipOnInk)
        }
        Spacer(Modifier.height(20.dp))
        Text("No chats yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Pair with a laptop or phone running LANDrop on this Wi-Fi. Your chat with it stays here, even when it's away.",
            style = MaterialTheme.typography.bodyMedium, color = colors.muted, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = findDevices, shape = RoundedCornerShape(24.dp)) { Text("Find devices") }
    }
}

/** Someone asks to pair: Allow or Decline, right where it's seen. */
@Composable
fun IncomingCard(node: Node, view: PairView) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(20.dp)).background(colors.chipOn).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(view.name, view.deviceId, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${view.name} wants to pair", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.foreground)
            Text(if (view.mode == "type") "You'll type the code it shows" else "You'll both check a code", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { node.scope.launch { node.pairing.allow(view.requestId, false) } }) { Text("Decline", color = colors.foreground) }
            Button(
                onClick = { node.scope.launch { node.pairing.allow(view.requestId, true) } },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentFill),
                shape = RoundedCornerShape(20.dp),
            ) { Text("Allow") }
        }
    }
}
