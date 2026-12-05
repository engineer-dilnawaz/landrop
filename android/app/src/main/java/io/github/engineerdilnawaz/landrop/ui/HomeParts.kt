package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// What the Chats, Devices, Clipboard and Notifications screens share.

private fun dayOffset(at: Long): Int {
    val then = Calendar.getInstance().apply { timeInMillis = at; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    val today = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    return ((today.timeInMillis - then.timeInMillis) / 86_400_000L).toInt()
}

/** The chat list's time: the time today, "Yesterday", the weekday within a week, else d/m/yy. */
fun listTime(at: Long): String = when (dayOffset(at)) {
    0 -> DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
    1 -> "Yesterday"
    in 2..6 -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(at))
    else -> SimpleDateFormat("d/M/yy", Locale.getDefault()).format(Date(at))
}

/** A day's label for grouping: Today, Yesterday, the weekday, or "5 Dec 2026". */
fun dayLabel(at: Long): String = when (dayOffset(at)) {
    0 -> "Today"
    1 -> "Yesterday"
    in 2..6 -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(at))
    else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(at))
}

/** "online", or when it was last here: "last seen today at 3:20 PM". */
fun lastSeen(online: Boolean, at: Long?): String {
    if (online) return "online"
    if (at == null) return "not seen yet"
    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
    return when (dayOffset(at)) {
        0 -> "last seen today at $time"
        1 -> "last seen yesterday at $time"
        else -> "last seen ${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(at))} at $time"
    }
}

/** How long ago, for clipboard entries: Just now, 5 min ago, 2 h ago, then the day and time. */
fun ago(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> "${dayLabel(at)}, ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))}"
    }
}

/** A device's face with a green dot when it's on this Wi-Fi now. */
@Composable
fun OnlineAvatar(name: String, seed: String, online: Boolean, size: Dp = 49.dp) {
    Box {
        Avatar(name, seed, size)
        if (online) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(16.dp).clip(CircleShape).background(colors.panel).padding(3.dp)
                    .clip(CircleShape).background(colors.accent),
            )
        }
    }
}

/** An 11sp uppercase section label, optionally with a count and a chevron that folds the section. */
@Composable
fun Section(text: String, count: Int? = null, open: Boolean? = null, onToggle: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().let { if (onToggle != null) it.clickable(onClick = onToggle) else it }.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, color = colors.muted)
        if (count != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                "$count", Modifier.clip(Squircle(6.dp)).background(colors.field).padding(horizontal = 6.dp, vertical = 1.dp),
                fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.muted,
            )
        }
        if (open != null) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.KeyboardArrowDown, if (open) "Fold" else "Unfold", Modifier.size(18.dp).rotate(if (open) 0f else -90f), tint = colors.muted)
        }
    }
}

/** A row's two lines: title over a muted subtitle. */
@Composable
fun TwoLines(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = colors.foreground, maxLines = 1)
        Text(subtitle, fontSize = 13.5.sp, color = colors.muted, maxLines = 1)
    }
}
