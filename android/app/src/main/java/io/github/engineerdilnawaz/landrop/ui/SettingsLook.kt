package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Node

// Appearance, and Chats (behaviour and look): the pages that change how LANDrop looks on this phone.

@Composable
fun AppearancePage(node: Node) {
    val theme = LocalLook.current.theme
    Text("Theme", Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
    Text(
        "Choose how LANDrop looks. System follows this device's light or dark setting.",
        Modifier.padding(horizontal = 24.dp, vertical = 4.dp), fontSize = 13.sp, color = colors.muted,
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((id, label) in listOf("system" to "System", "light" to "Light", "dark" to "Dark")) {
            val on = theme == id
            Column(
                Modifier.weight(1f).clip(squircle(22.dp)).background(if (on) colors.chipOn else colors.bar)
                    .clickable { node.save { store.setSetting("theme", id) } }.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ThemePreview(id, Modifier.fillMaxWidth().aspectRatio(0.72f))
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (on) colors.chipOnInk else colors.foreground)
                    Spacer(Modifier.width(6.dp))
                    PickMark(on, Modifier.size(18.dp))
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

/** A tiny chat in that theme's colours; System is split corner to corner. */
@Composable
private fun ThemePreview(id: String, modifier: Modifier) {
    val accent = colors.accentFill
    Canvas(modifier.clip(squircle(16.dp))) {
        fun scene(dark: Boolean) {
            val wall = if (dark) Color(0xFF0E1418) else Color(0xFFEFEAE2)
            val bar = if (dark) Color(0xFF1D262C) else Color(0xFFF0F2F5)
            val bubbleIn = if (dark) Color(0xFF202B31) else Color.White
            drawRect(wall)
            drawRect(bar, size = size.copy(height = size.height * 0.16f))
            drawCircle(accent.copy(alpha = 0.8f), size.width * 0.07f, Offset(size.width * 0.14f, size.height * 0.08f))
            val r = androidx.compose.ui.geometry.CornerRadius(size.width * 0.06f)
            drawRoundRect(bubbleIn, Offset(size.width * 0.08f, size.height * 0.26f), androidx.compose.ui.geometry.Size(size.width * 0.58f, size.height * 0.13f), r)
            drawRoundRect(accent.copy(alpha = if (dark) 0.55f else 0.3f), Offset(size.width * 0.34f, size.height * 0.45f), androidx.compose.ui.geometry.Size(size.width * 0.58f, size.height * 0.13f), r)
            drawRoundRect(bubbleIn, Offset(size.width * 0.08f, size.height * 0.64f), androidx.compose.ui.geometry.Size(size.width * 0.44f, size.height * 0.13f), r)
            drawRect(bar, Offset(0f, size.height * 0.86f), size.copy(height = size.height * 0.14f))
        }
        when (id) {
            "light" -> scene(false)
            "dark" -> scene(true)
            else -> {
                scene(false)
                val half = Path().apply { moveTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
                clipPath(half) { scene(true) }
            }
        }
    }
}

@Composable
fun ChatsSettingsPage(node: Node) {
    var part by remember { mutableStateOf("behaviour") }
    Segmented(listOf("behaviour" to "Behaviour", "appearance" to "Appearance"), part, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { part = it }
    if (part == "behaviour") ChatBehaviour(node) else ChatAppearance(node)
}

@Composable
private fun ChatBehaviour(node: Node) {
    val live = switchSetting(node, "live_typing", false)
    val upload = switchSetting(node, "upload_small", true)
    val mode = query(node, "type") { node.store.pairMode() }
    Card(Modifier.padding(top = 8.dp)) {
        SwitchRow(
            "Live typing",
            if (live) "You see what others write as they type it, if they turned this on too, and they see yours."
            else "Others only see that you're typing. Turn on to see each other's messages as they're written, with others who turned it on.",
            live,
        ) { on -> node.save { setSwitch("live_typing", on) } }
        SwitchRow(
            "Upload files under 500 MB",
            if (upload) "They're copied to the other device and stay after you leave. Bigger files stream live from this phone."
            else "Everything streams live from this phone: it opens at once, and leaves the chat when this phone goes offline.",
            upload,
        ) { on -> node.save { setSwitch("upload_small", on) } }
    }
    GroupLabel("Pairing confirms by")
    Card {
        RadioRow("Type the code", "The other device types the code this phone shows.", mode == "type") { node.save { store.setPairMode("type") } }
        RadioRow("Compare codes", "Both screens show a code; you both check they match.", mode == "compare") { node.save { store.setPairMode("compare") } }
    }
}

@Composable
private fun ChatAppearance(node: Node) {
    val look = LocalLook.current
    // The preview: three bubbles on the chosen wallpaper, in the chosen colour and size.
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(squircle(28.dp)).background(colors.wall),
    ) {
        WallpaperPattern(look.wallpaper, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PreviewBubble("Did the photos come through? 📸", "9:41 AM", mine = false, read = false)
            PreviewBubble("All of them, thanks!", "9:42 AM", mine = true, read = true)
            PreviewBubble("See you at 5", "9:42 AM", mine = true, read = false)
        }
    }

    GroupLabel("Colour")
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for (a in accents) {
            val on = a.id == look.accent
            // Picked: the swatch shrinks inside a ring of itself, with a gap of panel colour between.
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(a.swatch).clickable { node.save { store.setSetting("accent", a.id) } }
                    .let { if (on) it.padding(3.dp).clip(CircleShape).background(colors.panel).padding(3.dp).clip(CircleShape).background(a.swatch) else it },
            )
        }
    }

    GroupLabel("Text size")
    Segmented(listOf("small" to "Small", "medium" to "Medium", "large" to "Large"), look.textSize, Modifier.padding(horizontal = 16.dp)) { id ->
        node.save { store.setSetting("text_size", id) }
    }

    GroupLabel("Wallpaper")
    val papers = listOf("plain" to "Plain", "doodles" to "Doodles", "dots" to "Dots", "grid" to "Grid", "lines" to "Lines", "waves" to "Waves")
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in papers.chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((id, label) in row) {
                    val on = id == look.wallpaper
                    Column(Modifier.weight(1f).clickable { node.save { store.setSetting("wallpaper", id) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                        // Picked: a tick in the corner, no outline (the app draws no borders).
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(squircle(18.dp)).background(colors.wall)) {
                            WallpaperPattern(id, Modifier.matchParentSize())
                            if (on) Box(
                                Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).clip(CircleShape).background(colors.accentFill),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Ico.Tick, "Picked", Modifier.size(13.dp), tint = Color.White) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(label, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) colors.chipOnInk else colors.muted)
                    }
                }
            }
        }
    }
    Text(
        "Only changes how LANDrop looks on this device.",
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), fontSize = 13.sp, color = colors.muted,
    )
}

@Composable
private fun PreviewBubble(text: String, time: String, mine: Boolean, read: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Row(
            Modifier.widthIn(max = 260.dp).clip(Squircle(20.dp, 20.dp, if (mine) 4.dp else 20.dp, if (mine) 20.dp else 4.dp))
                .background(if (mine) colors.bubbleOut else colors.bubbleIn).padding(start = 12.dp, end = 10.dp, top = 7.dp, bottom = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(text, style = chatText, color = if (mine) colors.bubbleOutInk else colors.foreground, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            Text(time, fontSize = 11.sp, color = (if (mine) colors.bubbleOutInk else colors.muted).copy(alpha = 0.7f))
            if (mine) {
                Spacer(Modifier.width(3.dp))
                Icon(
                    if (read) Ico.Ticks else Ico.Tick, null, Modifier.size(15.dp),
                    tint = if (read) colors.tick else colors.bubbleOutInk.copy(alpha = 0.6f),
                )
            }
        }
    }
}

/** A wallpaper's pattern in the doodle colour, for the previews here. */
@Composable
private fun WallpaperPattern(id: String, modifier: Modifier) {
    val ink = colors.doodle.copy(alpha = 0.8f)
    Canvas(modifier) { pattern(id, ink) }
}

private fun DrawScope.pattern(id: String, ink: Color) {
    val u = density
    when (id) {
        "dots" -> {
            val step = 22 * u
            var y = step / 2
            while (y < size.height) { var x = step / 2; while (x < size.width) { drawCircle(ink, 1.5f * u, Offset(x, y)); x += step }; y += step }
        }
        "grid" -> {
            val step = 32 * u
            var x = 0f; while (x < size.width) { drawLine(ink, Offset(x, 0f), Offset(x, size.height), u); x += step }
            var y = 0f; while (y < size.height) { drawLine(ink, Offset(0f, y), Offset(size.width, y), u); y += step }
        }
        "lines" -> {
            val step = 14 * u
            var x = -size.height
            while (x < size.width) { drawLine(ink, Offset(x, size.height), Offset(x + size.height, 0f), u); x += step }
        }
        "waves" -> {
            val w = 40 * u; val h = 14 * u
            var y = h / 2
            while (y < size.height + h) {
                val path = Path().apply {
                    moveTo(-w, y)
                    var x = -w
                    while (x < size.width + w) { relativeQuadraticTo(w / 4, -h / 3, w / 2, 0f); relativeQuadraticTo(w / 4, h / 3, w / 2, 0f); x += w }
                }
                drawPath(path, ink, style = Stroke(u))
                y += h
            }
        }
        "doodles" -> {
            // Small scattered shapes: circles, plus signs and squiggles on a loose grid.
            val step = 36 * u
            var row = 0
            var y = step / 2
            while (y < size.height + step) {
                var x = if (row % 2 == 0) step / 2 else step
                var i = row
                while (x < size.width + step) {
                    when (i % 3) {
                        0 -> drawCircle(ink, 4 * u, Offset(x, y), style = Stroke(1.4f * u))
                        1 -> { drawLine(ink, Offset(x - 4 * u, y), Offset(x + 4 * u, y), 1.4f * u); drawLine(ink, Offset(x, y - 4 * u), Offset(x, y + 4 * u), 1.4f * u) }
                        else -> drawPath(Path().apply { moveTo(x - 6 * u, y); relativeQuadraticTo(3 * u, -5 * u, 6 * u, 0f); relativeQuadraticTo(3 * u, 5 * u, 6 * u, 0f) }, ink, style = Stroke(1.4f * u))
                    }
                    x += step; i++
                }
                y += step; row++
            }
        }
    }
}
