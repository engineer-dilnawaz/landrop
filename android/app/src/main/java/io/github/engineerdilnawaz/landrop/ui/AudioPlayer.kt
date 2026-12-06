package io.github.engineerdilnawaz.landrop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Message
import kotlin.math.abs

private val artColours = listOf(
    0xFF7C4DFF to 0xFF2F80ED, 0xFFE76F51 to 0xFFDB2777, 0xFF2A9D8F to 0xFF04855D, 0xFF6D28D9 to 0xFFDB2777, 0xFF0090FF to 0xFF12A594,
)

/**
 * An audio file full screen: its cover (the type on a gradient that breathes while playing), name and size, a big
 * waveform you can tap or drag to move through, its times, and back 10 s, play/pause, ahead 10 s and the speed.
 */
@Composable
fun AudioScreen(m: Message, a: Attach.Audio, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    val player = LocalPlayer.current
    val playing = player.isPlaying(m.id)
    val progress = player.at(m.id)
    val ext = a.name.substringAfterLast('.', "").uppercase().take(4).ifEmpty { "AUDIO" }
    val (top, bottom) = artColours[abs(a.name.hashCode()) % artColours.size]
    val breath by rememberInfiniteTransition(label = "breath").animateFloat(
        1f, 1.04f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "scale",
    )
    fun skip(by: Int) = player.seek(m.id, progress + by.toFloat() / a.seconds)

    Column(
        Modifier.fillMaxSize().background(colors.panel).clickable(interactionSource = null, indication = null) {}
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(Ico.Back, "Close", tint = colors.foreground) }
            Column(Modifier.weight(1f)) {
                Text(whoSent(m.senderId, m.senderName), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(chatInfoTime(m.createdAt), fontSize = 13.sp, color = colors.muted, maxLines = 1)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.fillMaxWidth(0.78f).aspectRatio(1f).scale(if (playing) breath else 1f).clip(Squircle(40.dp))
                    .background(Brush.linearGradient(listOf(Color(top), Color(bottom)))),
                contentAlignment = Alignment.Center,
            ) {
                Wave(a.name, 1f, playing, Color.White.copy(alpha = 0.9f), Color.White, Modifier.fillMaxWidth(0.6f).height(72.dp), count = 18)
                Text(ext, Modifier.align(Alignment.BottomStart).padding(20.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f))
            }
            Spacer(Modifier.height(36.dp))
            Text(a.name, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text("${bytes(a.size)} · $ext", fontSize = 14.sp, color = colors.muted)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp)) {
            // Tap or drag along the waveform to move through it.
            Wave(
                a.name, progress, playing, colors.accentFill, colors.foreground.copy(alpha = 0.18f),
                Modifier.fillMaxWidth().height(56.dp)
                    .pointerInput(m.id) { detectTapGestures { player.seek(m.id, it.x / size.width) } }
                    .pointerInput(m.id) { detectHorizontalDragGestures { change, _ -> player.seek(m.id, change.position.x / size.width) } },
                count = 56,
            )
            Spacer(Modifier.height(8.dp))
            Row {
                Text(clock((progress * a.seconds).toInt()), fontSize = 13.sp, color = colors.muted)
                Spacer(Modifier.weight(1f))
                Text("-" + clock(((1f - progress) * a.seconds).toInt()), fontSize = 13.sp, color = colors.muted)
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(64.dp)) { SpeedChip(player.speed(m.id), colors.foreground, big = true) { player.nextSpeed(m.id) } }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { skip(-10) }, Modifier.size(52.dp)) { Icon(Ico.Back10, "Back 10 seconds", Modifier.size(30.dp), tint = colors.foreground) }
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(colors.accentFill).clickable { player.toggle(m.id, a.name, a.seconds, a.asset) },
                    contentAlignment = Alignment.Center,
                ) { Icon(if (playing) Ico.PauseBold else Ico.PlayBold, if (playing) "Pause" else "Play", Modifier.size(30.dp), tint = Color.White) }
                Spacer(Modifier.width(16.dp))
                IconButton(onClick = { skip(10) }, Modifier.size(52.dp)) { Icon(Ico.Ahead10, "Ahead 10 seconds", Modifier.size(30.dp), tint = colors.foreground) }
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(64.dp))
            }
        }
    }
}
