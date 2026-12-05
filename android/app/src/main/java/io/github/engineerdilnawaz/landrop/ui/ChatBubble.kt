package io.github.engineerdilnawaz.landrop.ui

import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Message
import java.text.BreakIterator
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Name colours, as the laptop's colourFor (ui.tsx): a signed 31-hash of the id picks one of twelve. */
private val nameColours = listOf(
    0xFFE5484D, 0xFFF76B15, 0xFFD6409F, 0xFF8E4EC6, 0xFF6E56CF, 0xFF3E63DD,
    0xFF0090FF, 0xFF00A2C7, 0xFF12A594, 0xFF29A383, 0xFF46A758, 0xFFA18072,
).map(::Color)

fun nameColour(id: String): Color {
    var hash = 0
    for (c in id) hash = hash * 31 + c.code
    return nameColours[abs(hash % nameColours.size)]
}

/** "You" for this phone's own, else the sender's name. */
fun whoSent(senderId: String?, name: String) = if (senderId == "self") "You" else name

fun chatSameDay(a: Long, b: Long): Boolean {
    val x = Calendar.getInstance().apply { timeInMillis = a }
    val y = Calendar.getInstance().apply { timeInMillis = b }
    return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
}

/** Today, Yesterday, a weekday within the week, else "5 Dec 2026". */
fun chatDay(at: Long): String {
    val now = System.currentTimeMillis()
    return when {
        chatSameDay(at, now) -> "Today"
        chatSameDay(at, now - 86_400_000L) -> "Yesterday"
        now - at < 6 * 86_400_000L -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(at))
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(at))
    }
}

/** "5:20 PM", always on a 12-hour clock like the laptop. */
fun chatTime(at: Long): String = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(at))

fun chatInfoTime(at: Long): String = "${chatDay(at)}, ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))}"

/** How many emoji a message is, when it's nothing but emoji (up to 3); 0 otherwise. */
private fun emojiOnly(text: String): Int {
    val t = text.trim()
    if (t.isEmpty() || t.length > 40) return 0
    val it = BreakIterator.getCharacterInstance().apply { setText(t) }
    var count = 0
    var start = it.first()
    var end = it.next()
    while (end != BreakIterator.DONE) {
        val g = t.substring(start, end)
        if (g.isNotBlank()) {
            val cp = g.codePointAt(0)
            val emoji = Character.getType(cp) == Character.OTHER_SYMBOL.toInt() || cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF
            if (!emoji) return 0
            count++
        }
        start = end
        end = it.next()
    }
    return if (count in 1..3) count else 0
}

private val urlPattern = Regex("""(https?://|www\.)[^\s<>"]+[^\s<>".,;:!?)\]]""")

/** The message text with links, and any search matches marked. */
@Composable
private fun richText(text: String, query: String): AnnotatedString {
    val link = colors.link
    val mark = colors.accent.copy(alpha = 0.3f)
    return remember(text, query, link) {
        buildAnnotatedString {
            var at = 0
            for (m in urlPattern.findAll(text)) {
                plain(text.substring(at, m.range.first), query, mark)
                val url = m.value.let { if (it.startsWith("www.")) "https://$it" else it }
                withLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = link)))) { append(m.value) }
                at = m.range.last + 1
            }
            plain(text.substring(at), query, mark)
        }
    }
}

private fun AnnotatedString.Builder.plain(text: String, query: String, mark: Color) {
    if (query.isBlank()) { append(text); return }
    var at = 0
    while (true) {
        val i = text.indexOf(query, at, ignoreCase = true)
        if (i < 0) break
        append(text.substring(at, i))
        withStyle(SpanStyle(background = mark)) { append(text.substring(i, i + query.length)) }
        at = i + query.length
    }
    append(text.substring(at))
}

/** Where a long message is cut before "Read more": 600 characters or 12 lines, at a word. */
private fun cutPoint(text: String): Int? {
    var lines = 0
    var lineCut = -1
    for ((i, c) in text.withIndex()) if (c == '\n' && ++lines == 12) { lineCut = i; break }
    if (text.length <= 600 && lineCut < 0) return null
    val limit = if (lineCut in 0 until 600) lineCut else 600
    val space = text.lastIndexOf(' ', limit)
    return if (space > limit / 2) space else limit
}

/**
 * The mark on this phone's own messages: a clock while it waits in the outbox, two grey ticks once the other device
 * has it, two blue ticks once it's read there. (A paired message is only "sent" once it's delivered.)
 */
@Composable
fun MessageTicks(m: Message, theyRead: Long, tint: Color, size: Int = 15) {
    val read = theyRead >= m.createdAt
    Icon(
        when { read || m.delivered -> Ico.Ticks; else -> Ico.Clock },
        when { read -> "Read"; m.delivered -> "Delivered"; else -> "Waiting to send" },
        Modifier.size(size.dp),
        tint = if (read) colors.tick else tint,
    )
}

/**
 * A message: its bubble with an optional reply quote, text with links, and time with ticks. Swipe right to reply;
 * hold to pick. `first`/`last` say where it sits in its run, which decides the tail corner and the gap above it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatBubble(
    m: Message,
    theyRead: Long,
    first: Boolean,
    last: Boolean,
    pinned: Boolean,
    picked: Boolean,
    picking: Boolean,
    highlighted: Boolean,
    query: String,
    animate: Boolean,
    onReply: () -> Unit,
    onPick: () -> Unit,
    onQuote: (String) -> Unit,
) {
    val mine = m.senderId == "self"
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val swipe = remember { Animatable(0f) }
    val trigger = with(LocalDensity.current) { 56.dp.toPx() }
    val max = with(LocalDensity.current) { 72.dp.toPx() }
    val tail = 6.dp
    val round = 20.dp
    val shape = if (mine) Squircle(round, if (first) tail else round, round, round) else Squircle(if (first) tail else round, round, round, round)
    val ink = if (mine) colors.bubbleOutInk else colors.foreground
    val metaInk = ink.copy(alpha = 0.6f)
    val text = m.text.orEmpty()
    val emoji = emojiOnly(text)
    var expanded by rememberSaveable(m.id) { mutableStateOf(false) }
    val flash = remember { Animatable(0f) }
    LaunchedEffect(highlighted) {
        if (highlighted) { flash.snapTo(1f); flash.animateTo(0f, tween(1400)) }
    }
    // New messages rise in; ones already there when the chat opened just show.
    val shown = remember { MutableTransitionState(!animate).apply { targetState = true } }

    AnimatedVisibility(shown, enter = fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 3 } + expandVertically(tween(280))) {
        Row(
            Modifier.fillMaxWidth()
                .background(if (picked) colors.accent.copy(alpha = 0.15f) else colors.accent.copy(alpha = 0.18f * flash.value))
                .then(if (picking) Modifier.clickable(onClick = onPick) else Modifier)
                .padding(top = if (first) 12.dp else 2.dp)
                .pointerInput(picking) {
                    if (picking) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (swipe.value >= trigger) onReply()
                            scope.launch { swipe.animateTo(0f) }
                        },
                        onDragCancel = { scope.launch { swipe.animateTo(0f) } },
                    ) { change, delta ->
                        val before = swipe.value
                        val next = (before + delta).coerceIn(0f, max)
                        if (before < trigger && next >= trigger) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch { swipe.snapTo(next) }
                        change.consume()
                    }
                }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoxWithConstraints(Modifier.weight(1f)) {
                // Room beside the bubble for its copy button.
                val widest = minOf(maxWidth * 0.85f, maxWidth - 44.dp)
                // The reply arrow fades in behind the bubble as it's pulled.
                Icon(
                    Ico.Reply, null,
                    Modifier.align(Alignment.CenterStart).padding(start = 8.dp).size(22.dp).alpha((swipe.value / trigger).coerceIn(0f, 1f)),
                    tint = colors.muted,
                )
                Row(
                    Modifier.fillMaxWidth().offset { IntOffset(swipe.value.roundToInt(), 0) },
                    horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Copy always sits beside the bubble, on the outer side, like the laptop's.
                    val copy = @Composable { if (text.isNotEmpty() && !picking) CopyButton(text) }
                    if (mine) copy()
                    Column(
                        Modifier.widthIn(min = 76.dp, max = widest)
                            .clip(shape)
                            .background(if (emoji > 0) Color.Transparent else if (mine) colors.bubbleOut else colors.bubbleIn)
                            .combinedClickable(
                                onClick = { if (picking) onPick() },
                                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onPick() },
                            )
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                    ) {
                        m.replyTo?.let { r -> ChatQuote(r.senderId, r.senderName, r.preview, mine) { onQuote(r.id) } }
                        Box {
                            if (emoji > 0) {
                                Text(text, fontSize = when (emoji) { 1 -> 48.sp; 2 -> 40.sp; else -> 34.sp }, lineHeight = 56.sp, modifier = Modifier.padding(bottom = 14.dp))
                            } else {
                                val cut = if (expanded) null else cutPoint(text)
                                val more = colors.readMore
                                val body = richText(if (cut != null) text.substring(0, cut) else text, query)
                                val shownText = buildAnnotatedString {
                                    append(body)
                                    if (cut != null) {
                                        append("… ")
                                        withLink(LinkAnnotation.Clickable("more", TextLinkStyles(SpanStyle(color = more, fontWeight = FontWeight.Medium))) { expanded = true }) { append("Read more") }
                                    } else if (expanded) {
                                        append("  ")
                                        withLink(LinkAnnotation.Clickable("less", TextLinkStyles(SpanStyle(color = more, fontWeight = FontWeight.Medium))) { expanded = false }) { append("Read less") }
                                    }
                                    // Exactly the time's room at the end, so it sits on the last line when that has space
                                    // and wraps below it when it doesn't, never over the words.
                                    appendInlineContent("time", " ")
                                }
                                val measurer = rememberTextMeasurer()
                                val room = with(LocalDensity.current) {
                                    val time = measurer.measure(chatTime(m.createdAt), TextStyle(fontSize = 11.sp)).size.width.toDp()
                                    (time + 8.dp + (if (mine) 18.dp else 0.dp) + (if (pinned) 15.dp else 0.dp)).toSp()
                                }
                                Text(
                                    shownText, style = chatText, color = ink,
                                    inlineContent = mapOf("time" to InlineTextContent(Placeholder(room, 1.sp, PlaceholderVerticalAlign.TextBottom)) {}),
                                )
                            }
                            Row(Modifier.align(Alignment.BottomEnd).offset(y = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (pinned) {
                                    Icon(Ico.Pin, "Pinned", Modifier.size(12.dp), tint = metaInk)
                                    Spacer(Modifier.width(3.dp))
                                }
                                Text(chatTime(m.createdAt), fontSize = 11.sp, color = metaInk)
                                if (mine) {
                                    Spacer(Modifier.width(3.dp))
                                    MessageTicks(m, theyRead, metaInk)
                                }
                            }
                        }
                    }
                    if (!mine) copy()
                }
            }
            if (picking) {
                Spacer(Modifier.width(10.dp))
                PickMark(picked)
            }
        }
    }
}

/** Copies a message's words; the tick shows it worked, then it's back to the copy icon. */
@Composable
private fun CopyButton(text: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1500); copied = false } }
    Box(
        Modifier.padding(horizontal = 6.dp).size(32.dp).clip(CircleShape).background(colors.panel.copy(alpha = 0.9f))
            .clickable(onClickLabel = "Copy message") { clipboard.setText(AnnotatedString(text)); copied = true },
        contentAlignment = Alignment.Center,
    ) {
        // One size for both, so the tick lands exactly where the copy icon was (each is centred in it).
        Crossfade(copied, label = "copied") { done ->
            Icon(if (done) Ico.Tick else Ico.Copy, if (done) "Copied" else "Copy", Modifier.size(17.dp), tint = if (done) colors.accent else colors.muted)
        }
    }
}

/** A quoted message inside a bubble or the composer: a bar and the name in the sender's colour, two lines of it. */
@Composable
fun ChatQuote(senderId: String?, senderName: String, preview: String, onOwnBubble: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val tint = nameColour(senderId ?: senderName)
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = 6.dp).clip(Squircle(12.dp))
            .background(if (colors.dark) Color.Black.copy(alpha = 0.2f) else if (onOwnBubble) Color.Black.copy(alpha = 0.05f) else tint.copy(alpha = 0.08f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(tint))
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(whoSent(senderId, senderName), color = tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(preview, color = colors.foreground.copy(alpha = 0.75f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The day over its messages: a soft pill, small capitals. */
@Composable
fun DayChip(at: Long) {
    Box(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        Text(
            chatDay(at).uppercase(),
            Modifier.clip(Pill).background(colors.panel.copy(alpha = 0.85f)).padding(horizontal = 12.dp, vertical = 5.dp),
            fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = colors.muted,
        )
    }
}

/** At the top of the chat: who can read it, and the way to get earlier history back. */
@Composable
fun ScopeCard(name: String, onAskHistory: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
            .clip(Squircle(22.dp)).background(colors.panel.copy(alpha = 0.94f)).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Ico.Lock, background = colors.chipOn, tint = colors.chipOnInk, size = 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Just the two of you", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                Text("Sealed for this phone and $name, and never off this Wi-Fi.", fontSize = 13.sp, lineHeight = 18.sp, color = colors.muted)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().clip(Pill).background(colors.chipOn).clickable(onClick = onAskHistory).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ico.History, null, Modifier.size(16.dp), tint = colors.chipOnInk)
            Spacer(Modifier.width(8.dp))
            Text("Ask for your earlier messages", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.chipOnInk)
        }
    }
}
