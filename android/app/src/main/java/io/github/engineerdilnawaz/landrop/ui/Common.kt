package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.engineerdilnawaz.landrop.core.Node
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads from the store off the main thread, again whenever it changes: screens never wait on the database. */
@Composable
fun <T> query(node: Node, initial: T, vararg keys: Any?, read: () -> T): T {
    val version by node.store.changes.collectAsStateWithLifecycle()
    return produceState(initial, version, *keys) { value = withContext(Dispatchers.IO) { read() } }.value
}

/** Shades for initials, each with white text at 4.5:1 or more. */
private val shades = listOf(0xFF04855D, 0xFF1D4ED8, 0xFF7C3AED, 0xFFBE185D, 0xFFB45309, 0xFF0E7490, 0xFFB91C1C, 0xFF4B5563).map(::Color)

/** A device's circle: its initials on a shade picked from its id, so it looks the same everywhere in the app. */
@Composable
fun Avatar(name: String, seed: String, size: Dp = 48.dp, modifier: Modifier = Modifier) {
    val initials = name.split(Regex("[\\s·'’-]+")).filter { it.isNotEmpty() && it[0].isLetterOrDigit() }.take(2).joinToString("") { it.take(1).uppercase() }
    Box(
        modifier.size(size).clip(CircleShape).background(shades[Math.floorMod(seed.hashCode(), shades.size)]),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials.ifEmpty { "?" }, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.38f).sp)
    }
}

/** Today: the time. This week: the day. Older: the date. */
fun shortTime(at: Long): String {
    val then = Calendar.getInstance().apply { timeInMillis = at }
    val now = Calendar.getInstance()
    return when {
        then.get(Calendar.YEAR) == now.get(Calendar.YEAR) && then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) ->
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
        now.timeInMillis - at < 6 * 24 * 3600 * 1000L -> java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(Date(at))
        else -> DateFormat.getDateInstance(DateFormat.SHORT).format(Date(at))
    }
}

fun clockTime(at: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))

/** The words for why a pairing stopped. */
fun failedReason(reason: String, name: String): String = when (reason) {
    "declined" -> "$name declined."
    "mismatch" -> "The codes didn't match, so nothing was paired."
    "tries" -> "Too many wrong codes. Start again to get a new one."
    "expired" -> "Nobody answered in time."
    "cancelled" -> "Pairing was cancelled."
    "outdated" -> "That device needs the latest LANDrop. Update it there, then try again."
    "unreachable" -> "$name stopped answering. Check LANDrop is open there and you're on the same Wi-Fi."
    else -> "Pairing stopped."
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), modifier = modifier, style = MaterialTheme.typography.labelMedium, color = colors.muted, letterSpacing = 0.8.sp)
