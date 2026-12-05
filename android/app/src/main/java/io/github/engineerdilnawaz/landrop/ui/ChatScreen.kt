package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.engineerdilnawaz.landrop.LanDropApp
import io.github.engineerdilnawaz.landrop.core.Message
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** One paired chat: the messages both ways, with ticks for what the other side has and has read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(app: LanDropApp, chatId: String, go: Go) {
    val back = { go.back(); Unit }
    val node = app.node
    val deviceId = chatId.removePrefix("pair:")
    val device = query(node, null, chatId) { node.store.byId(deviceId) }
    val messages = query(node, emptyList(), chatId) { node.store.messages(chatId) }
    val theyRead = query(node, 0L, chatId) { node.store.readUpTo(chatId, deviceId) }
    val heard by node.discovery.heard.collectAsStateWithLifecycle()
    val typing by node.paired.typing.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Message?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmUnpair by remember { mutableStateOf(false) }
    val list = rememberLazyListState()

    // Open on screen: its messages are read, and need no notification.
    DisposableEffect(chatId) {
        app.openChat = chatId
        onDispose { if (app.openChat == chatId) app.openChat = null }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) list.animateScrollToItem(0)
        node.paired.read(chatId)
    }

    Column(Modifier.fillMaxSize().background(colors.wall)) {
        TopAppBar(
            navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(device?.name ?: "", device?.face ?: deviceId, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(device?.name ?: "", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                chatId in typing -> "typing…"
                                device?.unpaired == true -> "Unpaired"
                                heard.containsKey(deviceId) -> "Here"
                                else -> "Away · messages wait until it's back"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (chatId in typing) colors.accent else colors.muted,
                        )
                    }
                }
            },
            actions = {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                DropdownMenu(menu, onDismissRequest = { menu = false }, shadowElevation = 0.dp, tonalElevation = 0.dp, containerColor = colors.field) {
                    if (device?.unpaired == false) DropdownMenuItem(text = { Text("Unpair") }, onClick = { menu = false; confirmUnpair = true })
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bar),
        )

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, reverseLayout = true, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
            val newestFirst = messages.asReversed()
            items(newestFirst.size, key = { newestFirst[it].id }) { i ->
                val m = newestFirst[i]
                val older = newestFirst.getOrNull(i + 1)
                Bubble(m, theyRead, onReply = { replyTo = m }, onDelete = { node.paired.deleteForBoth(m.id) }, joined = older?.senderId == m.senderId && sameDay(older.createdAt, m.createdAt))
                if (older == null || !sameDay(older.createdAt, m.createdAt)) DayLabel(m.createdAt)
            }
            item { PrivateNote(device?.name ?: "") }
        }

        if (device?.unpaired == true) {
            Text(
                "You're no longer paired. History stays here; pair again from Devices to keep talking.",
                Modifier.fillMaxWidth().background(colors.bar).navigationBarsPadding().padding(20.dp),
                color = colors.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Column(Modifier.background(colors.bar).navigationBarsPadding().imePadding()) {
                replyTo?.let { r ->
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp).clip(RoundedCornerShape(12.dp)).background(colors.field).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(if (r.senderId == "self") "You" else r.senderName, color = colors.accent, style = MaterialTheme.typography.labelLarge)
                            Text(r.text ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.muted, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { replyTo = null }) { Icon(Icons.Outlined.Close, "Cancel reply") }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
                    TextField(
                        draft, { draft = it },
                        Modifier.weight(1f),
                        placeholder = { Text("Message") },
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 6,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = colors.panel, unfocusedContainerColor = colors.panel,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    val canSend = draft.isNotBlank()
                    IconButton(
                        onClick = {
                            node.paired.sendText(chatId, draft.trim(), replyTo?.id)
                            draft = ""
                            replyTo = null
                        },
                        enabled = canSend,
                        modifier = Modifier.size(52.dp).clip(CircleShape).background(if (canSend) colors.accentFill else colors.field),
                    ) { Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = if (canSend) Color.White else colors.muted) }
                }
            }
        }
    }

    if (confirmUnpair && device != null) {
        AlertDialog(
            onDismissRequest = { confirmUnpair = false },
            title = { Text("Unpair ${device.name}?") },
            text = { Text("Neither of you can send anything more until you pair again. This chat's history stays on both.") },
            confirmButton = { TextButton(onClick = { node.paired.unpair(device.id); confirmUnpair = false }) { Text("Unpair", color = colors.danger) } },
            dismissButton = { TextButton(onClick = { confirmUnpair = false }) { Text("Cancel") } },
        )
    }
}

private fun sameDay(a: Long, b: Long): Boolean {
    val x = Calendar.getInstance().apply { timeInMillis = a }
    val y = Calendar.getInstance().apply { timeInMillis = b }
    return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
}

@Composable
private fun DayLabel(at: Long) {
    val today = sameDay(at, System.currentTimeMillis())
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(
            if (today) "Today" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at)),
            Modifier.clip(RoundedCornerShape(10.dp)).background(colors.bar).padding(horizontal = 12.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium, color = colors.muted,
        )
    }
}

@Composable
private fun PrivateNote(name: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 12.dp).clip(RoundedCornerShape(12.dp)).background(colors.bar).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp), tint = colors.muted)
        Spacer(Modifier.width(8.dp))
        Text("Only you and $name can read this chat. It's sealed end to end and stays on your Wi-Fi.", style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(m: Message, theyRead: Long, onReply: () -> Unit, onDelete: () -> Unit, joined: Boolean) {
    val mine = m.senderId == "self"
    var menu by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val shape = RoundedCornerShape(18.dp, 18.dp, if (mine) 4.dp else 18.dp, if (mine) 18.dp else 4.dp)
    Row(
        Modifier.fillMaxWidth().padding(start = if (mine) 56.dp else 10.dp, end = if (mine) 10.dp else 56.dp, top = if (joined) 2.dp else 6.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Box {
            Column(
                Modifier.widthIn(min = 72.dp).clip(shape).background(if (mine) colors.bubbleOut else colors.bubbleIn)
                    .combinedClickable(onClick = {}, onLongClick = { menu = true })
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
            ) {
                m.replyTo?.let { r ->
                    Column(Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.06f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(if (r.senderId == "self") "You" else r.senderName, color = colors.accent, style = MaterialTheme.typography.labelMedium)
                        Text(r.preview, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = if (mine) colors.bubbleOutInk else colors.foreground)
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Text(m.text ?: "", color = if (mine) colors.bubbleOutInk else colors.foreground, style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    Text(clockTime(m.createdAt), style = MaterialTheme.typography.labelSmall, color = (if (mine) colors.bubbleOutInk else colors.muted).copy(alpha = 0.75f))
                    if (mine) {
                        Spacer(Modifier.width(4.dp))
                        val read = theyRead >= m.createdAt
                        Icon(
                            when { read -> Icons.Outlined.DoneAll; m.delivered -> Icons.Outlined.Done; else -> Icons.Outlined.Schedule },
                            when { read -> "Read"; m.delivered -> "Delivered"; else -> "Waiting to send" },
                            Modifier.size(15.dp), tint = if (read) colors.tick else colors.bubbleOutInk.copy(alpha = 0.7f),
                        )
                    }
                }
            }
            DropdownMenu(menu, onDismissRequest = { menu = false }, shadowElevation = 0.dp, tonalElevation = 0.dp, containerColor = colors.field) {
                DropdownMenuItem(text = { Text("Reply") }, onClick = { menu = false; onReply() })
                DropdownMenuItem(text = { Text("Copy") }, onClick = { menu = false; clipboard.setText(AnnotatedString(m.text ?: "")) })
                if (mine) DropdownMenuItem(text = { Text("Delete for both", color = colors.danger) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}
