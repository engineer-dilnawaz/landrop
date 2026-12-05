package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.automirrored.outlined.Shortcut
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Message
import io.github.engineerdilnawaz.landrop.core.PairedDevice

/** The chat's ⋮ menu. */
@Composable
fun ChatMenuSheet(
    name: String,
    pinned: Boolean,
    unpaired: Boolean,
    onDismiss: () -> Unit,
    onFiles: () -> Unit,
    onAskHistory: () -> Unit,
    onPin: () -> Unit,
    onClose: () -> Unit,
    onClear: () -> Unit,
    onUnpair: () -> Unit,
) = Sheet(onDismiss, name) {
    SheetItem("Media and files", Icons.Outlined.PermMedia) { onDismiss(); onFiles() }
    if (!unpaired) SheetItem("Ask $name for history", Icons.Outlined.History) { onDismiss(); onAskHistory() }
    SheetItem(if (pinned) "Unpin chat" else "Pin chat to top", Icons.Outlined.PushPin) { onDismiss(); onPin() }
    SheetItem("Close chat", Icons.Outlined.Close) { onDismiss(); onClose() }
    SheetItem("Clear chat", Icons.Outlined.DeleteSweep, danger = true) { onDismiss(); onClear() }
    if (!unpaired) SheetItem("Unpair", Icons.Outlined.LinkOff, danger = true) { onDismiss(); onUnpair() }
}

/** A question with Cancel and one danger answer. */
@Composable
fun ChatConfirmSheet(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) =
    Sheet(onDismiss, title, body) {
        SheetButtons(confirm, danger = true, onCancel = onDismiss, onConfirm = { onDismiss(); onConfirm() })
    }

/** What to do with the picked messages. */
@Composable
fun SelectionSheet(
    count: Int,
    canRemove: Boolean,
    hasText: Boolean,
    onDismiss: () -> Unit,
    onInfo: () -> Unit,
    onReply: () -> Unit,
    onForward: () -> Unit,
    onCopy: () -> Unit,
    onRemove: () -> Unit,
) = Sheet(onDismiss, if (count == 1) "1 message" else "$count messages") {
    if (count == 1) {
        SheetItem("Info", Icons.Outlined.Info) { onDismiss(); onInfo() }
        SheetItem("Reply", Icons.AutoMirrored.Outlined.Reply) { onDismiss(); onReply() }
    }
    SheetItem("Forward", Icons.AutoMirrored.Outlined.Shortcut) { onDismiss(); onForward() }
    if (hasText) SheetItem("Copy", Icons.Outlined.ContentCopy) { onDismiss(); onCopy() }
    if (canRemove) SheetItem("Remove for everyone", Icons.Outlined.Delete, danger = true) { onDismiss(); onRemove() }
}

/** Where to forward: every other paired chat. */
@Composable
fun ForwardSheet(count: Int, chats: List<PairedDevice>, onDismiss: () -> Unit, onPick: (PairedDevice) -> Unit) =
    Sheet(onDismiss, if (count == 1) "Forward message to" else "Forward $count messages to") {
        if (chats.isEmpty()) Text("There are no other chats yet.", Modifier.padding(horizontal = 24.dp, vertical = 16.dp), color = colors.muted, fontSize = 15.sp)
        for (d in chats) {
            Row(
                Modifier.fillMaxWidth().clickable { onDismiss(); onPick(d) }.padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(d.name, d.face ?: d.id, 40.dp)
                Spacer(Modifier.width(14.dp))
                Text(d.name, fontSize = 15.sp, color = colors.foreground)
            }
        }
    }

/** The + menu: what can be attached. */
@Composable
fun AttachSheet(onDismiss: () -> Unit, onPick: (String) -> Unit) = Sheet(onDismiss) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        AttachOption("Document", Icons.Outlined.Description, Color(0xFF7F66FF)) { onDismiss(); onPick("Document") }
        AttachOption("Photos & videos", Icons.Outlined.Image, Color(0xFF007BFC)) { onDismiss(); onPick("Photos & videos") }
        AttachOption("Camera", Icons.Outlined.CameraAlt, Color(0xFFFF2E74)) { onDismiss(); onPick("Camera") }
        AttachOption("Folder", Icons.Outlined.Folder, Color(0xFFFFBC38)) { onDismiss(); onPick("Folder") }
    }
}

@Composable
private fun AttachOption(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Column(
        Modifier.width(80.dp).clip(Squircle(16.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconTile(icon, background = tint, tint = Color.White, size = 56)
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = 12.sp, color = colors.foreground, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Who has a message: read, delivered, or still waiting, for the one device on the other side. */
@Composable
fun MessageInfoSheet(m: Message, device: PairedDevice?, theyRead: Long, onDismiss: () -> Unit) = Sheet(onDismiss, "Message info") {
    val mine = m.senderId == "self"
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(
            m.text.orEmpty(),
            Modifier.fillMaxWidth().clip(Squircle(18.dp)).background(if (mine) colors.bubbleOut else colors.field).padding(horizontal = 14.dp, vertical = 10.dp),
            color = if (mine) colors.bubbleOutInk else colors.foreground, style = chatText, maxLines = 4, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Text(if (mine) "Sent ${chatInfoTime(m.createdAt)}" else "Sent by ${m.senderName}, ${chatInfoTime(m.createdAt)}", fontSize = 13.sp, color = colors.muted)
    }
    if (!mine || device == null) {
        Spacer(Modifier.height(12.dp))
        return@Sheet
    }
    val read = theyRead >= m.createdAt
    val state = when { read -> 0; m.delivered -> 1; else -> 2 }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InfoTile("Read", if (state == 0) 1 else 0, colors.tick, Modifier.weight(1f))
        InfoTile("Delivered", if (state == 1) 1 else 0, colors.foreground, Modifier.weight(1f))
        InfoTile("Waiting", if (state == 2) 1 else 0, colors.foreground, Modifier.weight(1f))
    }
    Spacer(Modifier.height(12.dp))
    val (label, hint, icon) = when (state) {
        0 -> Triple("READ BY 1", null, Icons.Outlined.DoneAll)
        1 -> Triple("DELIVERED TO", "Has it, hasn't opened the chat yet.", Icons.Outlined.DoneAll)
        else -> Triple("NOT DELIVERED YET", "Offline since it was sent. They get it when they're back.", Icons.Outlined.Schedule)
    }
    SectionLabel(label, Modifier.padding(start = 24.dp, top = 8.dp))
    if (hint != null) Text(hint, Modifier.padding(horizontal = 24.dp, vertical = 2.dp), fontSize = 12.sp, color = colors.muted)
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(device.name, device.face ?: device.id, 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(device.name, fontSize = 15.sp, color = colors.foreground)
            if (state == 0) Text("Read", fontSize = 13.sp, color = colors.muted)
        }
        Icon(icon, null, Modifier.size(18.dp), tint = if (state == 0) colors.tick else colors.muted)
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun InfoTile(label: String, count: Int, tint: Color, modifier: Modifier) {
    Column(modifier.clip(Squircle(16.dp)).background(colors.bar).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$count", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = if (count > 0) tint else colors.muted)
        Text(label, fontSize = 12.sp, color = colors.muted)
    }
}
