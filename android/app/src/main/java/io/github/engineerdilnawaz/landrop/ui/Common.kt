package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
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
import io.github.engineerdilnawaz.landrop.R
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

/** The avatars, in apps/web/app/avatars.tsx's order: a seed picks the same one there and here. */
private val faces = listOf(
    R.drawable.avatar_panda, R.drawable.avatar_fox, R.drawable.avatar_cat, R.drawable.avatar_deer, R.drawable.avatar_dog,
    R.drawable.avatar_bear, R.drawable.avatar_rabbit, R.drawable.avatar_koala, R.drawable.avatar_tiger, R.drawable.avatar_lion,
    R.drawable.avatar_pig, R.drawable.avatar_frog, R.drawable.avatar_monkey, R.drawable.avatar_owl, R.drawable.avatar_penguin,
    R.drawable.avatar_chick, R.drawable.avatar_hamster, R.drawable.avatar_elephant, R.drawable.avatar_wolf, R.drawable.avatar_raccoon,
)

/** defaultAvatar() from avatars.tsx: a 31-based hash of the seed's UTF-16 units, kept to 32 bits. */
internal fun faceIndex(seed: String): Int {
    var hash = 0L
    for (c in seed) hash = (hash * 31 + c.code) and 0xFFFFFFFFL
    return (hash % faces.size).toInt()
}

/** A device's face: the animal its id picks, the same one laptops draw for it. */
@Composable
fun Avatar(name: String, seed: String, size: Dp = 48.dp, modifier: Modifier = Modifier) {
    Image(painterResource(faces[faceIndex(seed)]), name, modifier.size(size).clip(CircleShape))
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
