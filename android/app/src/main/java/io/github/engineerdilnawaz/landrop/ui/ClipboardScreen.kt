package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.itemsIndexed
import io.github.engineerdilnawaz.landrop.core.removeCopied
import io.github.engineerdilnawaz.landrop.core.copied
import io.github.engineerdilnawaz.landrop.core.Copied
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Clip
import io.github.engineerdilnawaz.landrop.core.Node
import kotlinx.coroutines.launch

/** What paired devices shared from their clipboards: tap to copy. A list, or a grid of cards. */
@Composable
fun ClipboardScreen(node: Node, go: Go, modifier: Modifier) {
    val clips = query(node, null as List<Clip>?) { node.store.clips() }
    val names = query(node, emptyMap()) { node.store.paired().associate { it.id to it.name } }
    val grid = query(node, false) { node.store.setting("clipboard_view") == "grid" }
    val selfId = node.store.identity.id
    val toaster = LocalToaster.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var search by rememberSaveable { mutableStateOf("") }
    var whoCopied by remember { mutableStateOf<Clip?>(null) }
    // Copied: what this phone copied, kept only here. Shared: what you and your paired devices shared.
    var tab by rememberSaveable { mutableStateOf("copied") }
    val copiedList = query(node, null as List<Copied>?) { node.store.copied() }

    val q = search.trim().lowercase()
    val shown = clips.orEmpty().filter { q.isEmpty() || it.text.lowercase().contains(q) }
    fun mine(c: Clip) = c.deviceId == selfId || c.deviceId == "self"
    fun copy(c: Clip) {
        clipboard.setText(AnnotatedString(c.text))
        if (!mine(c)) node.paired.copiedClip(c)
        toaster.show("Copied")
    }
    val copies by node.paired.copies.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize().background(colors.panel)) {
        Header("Clipboard") {
            ViewToggle(grid) { wantGrid -> node.scope.launch { node.store.setSetting("clipboard_view", if (wantGrid) "grid" else "list") } }
        }
        LazyVerticalGrid(
            GridCells.Fixed(if (grid) 2 else 1),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = BarSpace),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(if (grid) 10.dp else 0.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Segmented(listOf("copied" to "Copied", "shared" to "Shared"), tab, Modifier.padding(top = 4.dp)) { tab = it }
                    SearchField(search, { search = it }, if (tab == "copied") "Search what you copied" else "Search shared text", Modifier.padding(vertical = 12.dp))
                }
            }
            if (tab == "copied") {
                val items = copiedList.orEmpty().filter { q.isEmpty() || it.text.lowercase().contains(q) }
                val sharedTexts = clips.orEmpty().filter(::mine).map { it.text }.toSet()
                if (copiedList != null && items.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    if (q.isNotEmpty()) EmptyState(Ico.Search, "Nothing found", "Nothing you copied matches “$search”.")
                    else EmptyState(Ico.Copy, "Nothing copied yet", "Copy text in any app, then open LANDrop: it's kept here, on this phone only. Share any of it with one tap.")
                }
                itemsIndexed(items, key = { _, c -> c.id }) { i, c ->
                    if (!grid && i > 0) ListDivider()
                    CopiedEntry(
                        c, grid, shared = c.text in sharedTexts,
                        onCopy = { clipboard.setText(AnnotatedString(c.text)); toaster.show("Copied") },
                        onShare = { node.paired.shareClip(c.text); toaster.show("Shared with your paired devices") },
                        onRemove = { node.scope.launch { node.store.removeCopied(c.id) } },
                    )
                }
                return@LazyVerticalGrid
            }
            if (clips != null && shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    if (q.isNotEmpty()) EmptyState(Ico.Search, "Nothing found", "No shared text matches “$search”.")
                    else EmptyState(Ico.Clipboard, "Nothing shared yet", "Share something from Copied, or wait for a paired device to share; it shows up here.")
                }
            }
            itemsIndexed(shown, key = { _, c -> c.deviceId + c.id }) { i, c ->
                if (!grid && i > 0) ListDivider()
                ClipEntry(
                    c, grid, if (mine(c)) "You" else names[c.deviceId] ?: "A paired device", mine(c),
                    onCopy = { copy(c) }, onWho = { whoCopied = c },
                    onStop = { node.paired.unshareClip(c) },
                )
            }
        }
    }

    whoCopied?.let { c ->
        Sheet(onDismiss = { whoCopied = null }, title = "Who copied it") {
            Text(
                c.text, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp).clip(Squircle(16.dp)).background(colors.field).padding(14.dp),
                fontSize = 14.sp, color = colors.foreground, maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
            val who = copies[c.id].orEmpty()
            if (who.isEmpty()) Text("No one has copied it yet. Devices show up here as soon as they do.", Modifier.padding(24.dp), fontSize = 14.sp, color = colors.muted)
            else {
                Spacer(Modifier.height(8.dp))
                for ((id, at) in who.reversed()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(names[id].orEmpty(), id, 36.dp, deviceId = id)
                        Spacer(Modifier.width(12.dp))
                        Text(names[id] ?: "A paired device", Modifier.weight(1f), fontSize = 15.sp, color = colors.foreground)
                        Text(shortTime(at), fontSize = 13.sp, color = colors.muted)
                    }
                }
            }
        }
    }
}

/** List or grid, as two icons in a pill; the chosen one sits on a panel-coloured squircle. */
@Composable
private fun ViewToggle(grid: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.padding(end = 4.dp).clip(Pill).background(colors.field).padding(3.dp)) {
        ToggleIcon(Ico.List, "List", !grid) { onChange(false) }
        ToggleIcon(Ico.Grid, "Grid", grid) { onChange(true) }
    }
}

@Composable
private fun ToggleIcon(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(Pill).background(if (on) colors.panel else colors.field).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(18.dp), tint = if (on) colors.foreground else colors.muted) }
}

/** The card that sends what this phone copied to paired devices. */
/** A hairline between list rows. */
@Composable
private fun ListDivider() = Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(colors.divider))

/** Something this phone copied: tap to copy it again, share it with paired devices, or remove it. */
@Composable
private fun CopiedEntry(c: Copied, grid: Boolean, shared: Boolean, onCopy: () -> Unit, onShare: () -> Unit, onRemove: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().then(if (grid) Modifier.aspectRatio(1f) else Modifier).clip(if (grid) Squircle(22.dp) else Squircle(18.dp)).background(if (grid) colors.field else colors.panel)
            .clickable(onClick = onCopy).padding(horizontal = if (grid) 14.dp else 8.dp, vertical = 12.dp),
    ) {
        // In the grid every tile is square: the words take what room is left, the buttons sit at the foot.
        Text(c.text, if (grid) Modifier.weight(1f) else Modifier, fontSize = 15.sp, color = colors.foreground, maxLines = if (grid) 5 else 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ago(c.at), fontSize = 12.sp, color = colors.muted, maxLines = 1, modifier = Modifier.weight(1f))
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
                Icon(Ico.Trash, "Remove", Modifier.size(17.dp), tint = colors.muted)
            }
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onCopy), contentAlignment = Alignment.Center) {
                Icon(Ico.Copy, "Copy", Modifier.size(17.dp), tint = colors.muted)
            }
        }
        Spacer(Modifier.height(4.dp))
        if (shared) Text("Shared", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.chipOnInk)
        else ChipAction("Share", onClick = onShare)
    }
}

@Composable
private fun ClipEntry(c: Clip, grid: Boolean, who: String, mine: Boolean, onCopy: () -> Unit, onWho: () -> Unit, onStop: () -> Unit) {
    val shape = if (grid) Squircle(22.dp) else Squircle(18.dp)
    Column(
        Modifier.fillMaxWidth().then(if (grid) Modifier.aspectRatio(1f) else Modifier).clip(shape).background(if (grid) colors.field else colors.panel).clickable(onClick = onCopy)
            .padding(horizontal = if (grid) 14.dp else 8.dp, vertical = 12.dp),
    ) {
        // In the grid every tile is square: the words take what room is left, the buttons sit at the foot.
        Text(c.text, if (grid) Modifier.weight(1f) else Modifier, fontSize = 15.sp, color = colors.foreground, maxLines = if (grid) 5 else 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$who · ${ago(c.at)}", fontSize = 12.sp, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onCopy), contentAlignment = Alignment.Center) {
                Icon(Ico.Copy, "Copy", Modifier.size(17.dp), tint = colors.muted)
            }
        }
        if (mine) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("No one has copied it yet", fontSize = 12.sp, color = colors.muted, modifier = Modifier.weight(1f))
                Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onWho), contentAlignment = Alignment.Center) {
                    Icon(Ico.Eye, "See who copied it", Modifier.size(17.dp), tint = colors.muted)
                }
            }
            Spacer(Modifier.height(4.dp))
            ChipAction("Stop sharing", danger = true, onClick = onStop)
        }
    }
}
