package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Node

/** A chat's photos, videos and files, in two tabs. Files don't travel between paired devices yet, so both start empty. */
@Composable
fun ChatFilesScreen(node: Node, chatId: String, go: Go) {
    val device = query(node, null, chatId) { node.store.byId(chatId.removePrefix("pair:")) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val media = 0
    val files = 0

    Column(Modifier.fillMaxSize().background(colors.panel)) {
        Header(device?.name.orEmpty(), "Media and files", back = { go.back() })
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val half = maxWidth / 2
            val at by animateDpAsState(if (tab == 0) 0.dp else half, label = "tab")
            Row(Modifier.fillMaxWidth()) {
                for ((i, label) in listOf("Media ($media)", "Files ($files)").withIndex()) {
                    Box(Modifier.weight(1f).clickable { tab = i }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (tab == i) colors.accent else colors.muted)
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomStart).offset(x = at + half / 4).width(half / 2).height(3.dp).clip(Pill).background(colors.accent))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
        if (tab == 0) EmptyState(Icons.Outlined.PhotoLibrary, "No photos or videos yet", "Photos and videos sent in this chat show up here.")
        else EmptyState(Icons.Outlined.Description, "No files yet", "Files sent in this chat show up here.")
    }
}
