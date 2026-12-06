package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Something a chat wants you to see under its header: a small label (`title`), one line (`body`), and what a tap does.
 * `progress` draws a thin bar under it; `onClose` adds a dismiss button.
 */
class Notice(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val body: String,
    val progress: Float? = null,
    val onClose: (() -> Unit)? = null,
    val onAction: () -> Unit,
)

/**
 * The bar under a chat's header, as the pinned message always was. With more than one notice it's a carousel: swipe up
 * or down for the next, one at a time, and a slim track at the left shows which one of how many you're on.
 */
@Composable
fun NoticeBanner(notices: List<Notice>) {
    // The last ones shown, so the bar can fold away showing what it was rather than going blank.
    var shown by remember { mutableStateOf(notices) }
    if (notices.isNotEmpty()) shown = notices
    AnimatedVisibility(notices.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        val pager = rememberPagerState { shown.size }
        Row(Modifier.fillMaxWidth().height(60.dp).background(colors.panel), verticalAlignment = Alignment.CenterVertically) {
            Track(shown.size, pager.currentPage + pager.currentPageOffsetFraction)
            VerticalPager(pager, Modifier.weight(1f).fillMaxHeight(), key = { shown[it].key }) { i ->
                Line(shown[i])
            }
        }
    }
}

/** Which notice of how many: a segment per notice down the left edge, the current one in the accent. */
@Composable
private fun Track(count: Int, at: Float) {
    Column(
        Modifier.padding(start = 12.dp).width(3.dp).height(40.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(count) { i ->
            val on by animateFloatAsState(if (kotlin.math.abs(at - i) < 0.5f) 1f else 0f, label = "track")
            Box(
                Modifier.weight(1f).fillMaxWidth().clip(Pill)
                    .background(androidx.compose.ui.graphics.lerp(colors.muted.copy(alpha = 0.25f), colors.accentFill, on)),
            )
        }
    }
}

@Composable
private fun Line(n: Notice) {
    Box(Modifier.fillMaxWidth().fillMaxHeight().clickable(onClick = n.onAction)) {
        Row(Modifier.fillMaxHeight().padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(n.icon, background = colors.chipOn, tint = colors.chipOnInk, size = 34)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(end = if (n.onClose == null) 12.dp else 0.dp)) {
                Text(n.title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(n.body, fontSize = 14.sp, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            n.onClose?.let { close -> IconButton(onClick = close) { Icon(Ico.Close, "Dismiss", tint = colors.muted) } }
        }
        n.progress?.let { p ->
            val f by animateFloatAsState(p.coerceIn(0f, 1f), label = "progress")
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(f).height(2.dp).background(colors.accentFill))
        }
    }
}
