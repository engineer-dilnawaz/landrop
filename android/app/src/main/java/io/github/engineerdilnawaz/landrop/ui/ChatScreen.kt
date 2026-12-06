package io.github.engineerdilnawaz.landrop.ui

import io.github.engineerdilnawaz.landrop.core.pairChatId
import androidx.compose.animation.animateContentSize
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberUpdatedState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.engineerdilnawaz.landrop.LanDropApp
import io.github.engineerdilnawaz.landrop.core.Message
import kotlinx.coroutines.launch

/** A row of the message list, newest first: a message with its place in its run, a day chip, or the card at the top. */
private sealed interface Line {
    val key: String
    class Msg(val m: Message, val first: Boolean, val last: Boolean) : Line { override val key = m.id }
    class Day(val at: Long, id: String) : Line { override val key = "day:$id" }
    object Scope : Line { override val key = "scope" }
}

/** A new run starts with another sender, another day, or after a quarter of an hour's quiet. */
private fun sameRun(a: Message, b: Message) =
    a.senderId == b.senderId && chatSameDay(a.createdAt, b.createdAt) && kotlin.math.abs(a.createdAt - b.createdAt) <= 15 * 60_000L

private fun lines(newestFirst: List<Message>): List<Line> = buildList {
    for ((i, m) in newestFirst.withIndex()) {
        val newer = newestFirst.getOrNull(i - 1)
        val older = newestFirst.getOrNull(i + 1)
        add(Line.Msg(m, first = older == null || !sameRun(older, m), last = newer == null || !sameRun(m, newer)))
        if (older == null || !chatSameDay(older.createdAt, m.createdAt)) add(Line.Day(m.createdAt, m.id))
    }
    add(Line.Scope)
}

/** What a confirm sheet is asking. */
private enum class Ask { Clear, Unpair, Remove }

/** One paired chat: its messages over the wallpaper, search, picking, and the composer. */
@Composable
fun ChatScreen(app: LanDropApp, chatId: String, go: Go) {
    val node = app.node
    val toaster = LocalToaster.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val deviceId = chatId.removePrefix("pair:")
    val device = query(node, null, chatId) { node.store.byId(deviceId) }
    val messages = query(node, emptyList(), chatId) { node.store.messages(chatId) }
    val theyRead = query(node, 0L, chatId) { node.store.readUpTo(chatId, deviceId) }
    val pinnedChats = query(node, emptyList()) { node.store.list("pinned_chats") }
    val pinnedIds = query(node, emptyList(), chatId) { node.store.list("pinned_messages:$chatId") }
    val others = query(node, emptyList(), chatId) { node.store.paired().filter { it.id != deviceId && !it.unpaired } }
    val asked = query(node, null, chatId) { node.paired.asked(deviceId) }
    val heard by node.discovery.heard.collectAsStateWithLifecycle()
    val typing by node.paired.typing.collectAsStateWithLifecycle()
    val name = device?.name.orEmpty()
    val unpaired = device?.unpaired == true
    val list = rememberLazyListState()
    val opened = remember { System.currentTimeMillis() }

    var draft by remember { mutableStateOf("") }
    // Tells the other side while this phone types, with the draft too when Live typing is on. "typing…" alone goes
    // at most every few seconds; a live draft goes on every change, so it appears letter by letter there.
    val live = query(node, false) { node.store.switch("live_typing", false) }
    var told by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    LaunchedEffect(draft, live) {
        val typing = draft.isNotBlank()
        if (!typing) {
            if (told?.second == true) { node.paired.sendTyping(chatId, false, null); told = System.currentTimeMillis() to false }
            return@LaunchedEffect
        }
        told?.takeIf { it.second && !live }?.let { delay((it.first + TYPING_EVERY_MS - System.currentTimeMillis()).coerceAtLeast(0)) }
        node.paired.sendTyping(chatId, true, if (live) draft else null)
        told = System.currentTimeMillis() to true
    }
    // Leaving the chat stops typing there.
    val stillTyping by rememberUpdatedState(told?.second == true)
    DisposableEffect(chatId) { onDispose { if (stillTyping) node.paired.sendTyping(chatId, false, null) } }
    var replyTo by remember { mutableStateOf<Message?>(null) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var searching by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var match by remember { mutableIntStateOf(0) }
    var flash by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var actions by remember { mutableStateOf(false) }
    var attach by remember { mutableStateOf(false) }
    var forward by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<Message?>(null) }
    var ask by remember { mutableStateOf<Ask?>(null) }

    // Open on screen: its messages are read, and need no notification.
    DisposableEffect(chatId) {
        app.openChat = chatId
        onDispose { if (app.openChat == chatId) app.openChat = null }
    }
    LaunchedEffect(messages.size) {
        val newest = messages.lastOrNull()
        if (newest != null && (list.firstVisibleItemIndex <= 2 || newest.senderId == "self")) list.animateScrollToItem(0)
        node.paired.read(chatId)
    }

    val newestFirst = remember(messages) { messages.asReversed() }
    val rows = remember(newestFirst) { lines(newestFirst) }
    val byId = remember(messages) { messages.associateBy { it.id } }
    val matches = remember(newestFirst, search) {
        if (search.isBlank()) emptyList() else newestFirst.filter { it.text?.contains(search, ignoreCase = true) == true }.map { it.id }
    }
    val pinnedMessage = pinnedIds.lastOrNull { it in byId }?.let(byId::get)

    /** Brings a message into the middle of the list and flashes it. */
    fun jumpTo(id: String) {
        val i = rows.indexOfFirst { it.key == id }
        if (i < 0) return
        scope.launch {
            list.animateScrollToItem(i, -list.layoutInfo.viewportSize.height / 3)
            flash = null
            flash = id
        }
    }
    LaunchedEffect(matches, match) { matches.getOrNull(match)?.let(::jumpTo) }

    fun togglePick(id: String) { picked = if (id in picked) picked - id else picked + id }
    fun togglePinChat() {
        val on = chatId in pinnedChats
        if (!on && pinnedChats.size >= 2) { toaster.show("You can pin up to 2 chats. Unpin one first.", alert = true); return }
        node.scope.launch { node.store.setList("pinned_chats", if (on) pinnedChats - chatId else pinnedChats + chatId) }
    }
    fun togglePinMessage(id: String) {
        node.scope.launch { node.store.setList("pinned_messages:$chatId", if (id in pinnedIds) pinnedIds - id else pinnedIds + id) }
    }
    val soon = { what: String -> toaster.show("$what is coming soon") }
    val askHistory = {
        if (unpaired) toaster.show("You're no longer paired with $name. Pair again to ask.", alert = true)
        else {
            node.paired.askHistory(chatId)
            toaster.show("Asked $name. Nothing comes until they allow it.")
        }
    }

    BackHandler(picked.isNotEmpty() || searching) {
        if (picked.isNotEmpty()) picked = emptySet() else { searching = false; search = "" }
    }

    Box(Modifier.fillMaxSize()) {
        ChatWallpaper(LocalLook.current.wallpaper, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize()) {
            when {
                picked.isNotEmpty() -> PickingBar(
                    count = picked.size,
                    pinned = picked.size == 1 && picked.first() in pinnedIds,
                    onCancel = { picked = emptySet() },
                    onPin = if (picked.size == 1) ({ togglePinMessage(picked.first()); picked = emptySet() }) else null,
                    onMore = { actions = true },
                )
                searching -> SearchBar(
                    search, { search = it; match = 0 },
                    status = if (search.isBlank()) null else if (matches.isEmpty()) "No results" else "${match + 1} of ${matches.size}",
                    canOlder = match < matches.size - 1, canNewer = match > 0,
                    onOlder = { match++ }, onNewer = { match-- },
                    onClose = { searching = false; search = "" },
                )
                else -> ChatBar(
                    name = name, seed = device?.face ?: deviceId, deviceId = deviceId,
                    status = when {
                        chatId in typing -> "typing…"
                        unpaired -> "Unpaired"
                        heard.containsKey(deviceId) -> "Here, on this Wi-Fi"
                        else -> "Away · messages wait until $name is back"
                    },
                    typing = chatId in typing,
                    onBack = { go.back() },
                    onTitle = { go.files(chatId) },
                    onSearch = { searching = true },
                    onMore = { menu = true },
                )
            }

            pinnedMessage?.let { p ->
                PinnedBanner(p, onOpen = { jumpTo(p.id) }, onUnpin = { togglePinMessage(p.id) })
            }

            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = list,
                reverseLayout = true,
                // A short chat starts at the top, the card just under the header; a long one fills up from the bottom.
                verticalArrangement = Arrangement.Top,
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
            ) {
                items(rows.size, key = { rows[it].key }, contentType = { rows[it]::class }) { i ->
                    when (val row = rows[i]) {
                        is Line.Msg -> ChatBubble(
                            m = row.m,
                            theyRead = theyRead,
                            first = row.first,
                            last = row.last,
                            pinned = row.m.id in pinnedIds,
                            picked = row.m.id in picked,
                            picking = picked.isNotEmpty(),
                            highlighted = flash == row.m.id,
                            query = if (searching) search else "",
                            animate = row.m.createdAt > opened,
                            onReply = { replyTo = row.m },
                            onPick = { togglePick(row.m.id) },
                            onQuote = ::jumpTo,
                        )
                        is Line.Day -> DayChip(row.at)
                        Line.Scope -> ScopeCard(name, askHistory)
                    }
                }
            }

            // A history this phone asked for: waiting to be allowed, then coming in, as on the laptops.
            asked?.let { a ->
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (a.total == null) "Waiting for $name to allow it" else "Getting history… ${a.got} of ${a.total}",
                        Modifier.clip(Pill).background(colors.panel.copy(alpha = 0.94f)).padding(horizontal = 12.dp, vertical = 5.dp),
                        fontSize = 13.sp, color = colors.muted,
                    )
                }
            }

            AnimatedVisibility(chatId in typing, enter = fadeIn(), exit = fadeOut()) { TypingBubble(typing[chatId]?.draft) }

            if (unpaired) UnpairedFooter(name) { go.back(); go.tab(Tab.Devices) }
            else Composer(
                draft = draft,
                onDraft = { draft = it },
                replyTo = replyTo,
                onCancelReply = { replyTo = null },
                onAttach = { attach = true },
                onSend = {
                    node.paired.sendText(chatId, draft.trim(), replyTo?.id)
                    draft = ""
                    replyTo = null
                },
            )
        }
    }

    if (menu) ChatMenuSheet(
        name = name, pinned = chatId in pinnedChats, unpaired = unpaired,
        onDismiss = { menu = false },
        onFiles = { go.files(chatId) },
        onAskHistory = askHistory,
        onPin = ::togglePinChat,
        onClose = { go.back() },
        onClear = { ask = Ask.Clear },
        onUnpair = { ask = Ask.Unpair },
    )
    if (actions) {
        val chosen = messages.filter { it.id in picked }
        SelectionSheet(
            count = chosen.size,
            canRemove = chosen.isNotEmpty() && chosen.all { it.senderId == "self" },
            hasText = chosen.any { !it.text.isNullOrEmpty() },
            onDismiss = { actions = false },
            onInfo = { info = chosen.firstOrNull(); picked = emptySet() },
            onReply = { replyTo = chosen.firstOrNull(); picked = emptySet() },
            onForward = { forward = true },
            onCopy = {
                val text = if (chosen.size == 1) chosen[0].text.orEmpty()
                else chosen.filter { !it.text.isNullOrEmpty() }.joinToString("\n") { "${whoSent(it.senderId, it.senderName)}: ${it.text}" }
                clipboard.setText(AnnotatedString(text))
                toaster.show(if (chosen.size == 1) "Copied" else "Copied ${chosen.size} messages")
                picked = emptySet()
            },
            onRemove = { ask = Ask.Remove },
        )
    }
    if (forward) ForwardSheet(picked.size, others, onDismiss = { forward = false }) { to ->
        // Their words go, oldest first, as new messages from this phone.
        val texts = messages.filter { it.id in picked && !it.text.isNullOrEmpty() }.map { it.text!! }
        for (t in texts) node.paired.sendText(pairChatId(to.id), t)
        toaster.show(if (texts.size == 1) "Forwarded to ${to.name}" else "Forwarded ${texts.size} messages to ${to.name}", action = "Open") { go.chat(pairChatId(to.id)) }
        picked = emptySet()
    }
    if (attach) AttachSheet(onDismiss = { attach = false }) { soon(if (it == "Folder") "Sending folders" else "Sending files") }
    info?.let { m -> MessageInfoSheet(m, device, theyRead) { info = null } }
    when (ask) {
        Ask.Clear -> ChatConfirmSheet(
            "Clear $name?", "All messages so far are removed from this device. $name keeps theirs.", "Clear chat",
            onDismiss = { ask = null },
        ) { node.scope.launch { node.store.clearChat(chatId) } }
        Ask.Unpair -> ChatConfirmSheet(
            "Unpair $name?", "Neither of you can send anything more until you pair again. This chat's history stays on both.", "Unpair",
            onDismiss = { ask = null },
        ) { node.paired.unpair(deviceId) }
        Ask.Remove -> ChatConfirmSheet(
            if (picked.size == 1) "Remove this message for everyone?" else "Remove ${picked.size} messages for everyone?",
            "They disappear from every device in this chat. This can't be undone.", "Remove",
            onDismiss = { ask = null },
        ) {
            for (id in picked) node.paired.deleteForBoth(id)
            picked = emptySet()
        }
        null -> {}
    }
}

/** The header: back, who it is and whether they're here, search and the menu. */
@Composable
private fun ChatBar(name: String, seed: String, deviceId: String, status: String, typing: Boolean, onBack: () -> Unit, onTitle: () -> Unit, onSearch: () -> Unit, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(colors.panel).statusBarsPadding().height(64.dp).padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Ico.Back, "Back", tint = colors.foreground) }
        Row(Modifier.weight(1f).clip(Squircle(14.dp)).clickable(onClick = onTitle).padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(name, seed, 40.dp, deviceId = deviceId)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Too long to fit: it scrolls by slowly, round and round, instead of being cut short.
                Text(
                    status, Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, spacing = MarqueeSpacing(32.dp), velocity = 28.dp),
                    fontSize = 13.sp, color = if (typing) colors.accent else colors.muted, maxLines = 1,
                )
            }
        }
        IconButton(onClick = onSearch) { Icon(Ico.Search, "Search this chat", tint = colors.foreground) }
        IconButton(onClick = onMore) { Icon(Ico.More, "Chat menu", tint = colors.foreground) }
    }
}

/** While picking: how many, pin when it's one, and the rest under ⋮. */
@Composable
private fun PickingBar(count: Int, pinned: Boolean, onCancel: () -> Unit, onPin: (() -> Unit)?, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(colors.panel).statusBarsPadding().height(64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onCancel) { Icon(Ico.Close, "Cancel selection", tint = colors.foreground) }
        Text("$count", Modifier.weight(1f).padding(start = 8.dp), fontSize = 17.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
        if (onPin != null) IconButton(onClick = onPin) {
            Icon(Ico.Pin, if (pinned) "Unpin" else "Pin", tint = if (pinned) colors.accent else colors.foreground)
        }
        IconButton(onClick = onMore) { Icon(Ico.More, "More actions", tint = colors.foreground) }
    }
}

/** Search in this chat: the field, which match of how many, and steps to older and newer ones. */
@Composable
private fun SearchBar(
    value: String,
    onChange: (String) -> Unit,
    status: String?,
    canOlder: Boolean,
    canNewer: Boolean,
    onOlder: () -> Unit,
    onNewer: () -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().background(colors.panel).statusBarsPadding().height(64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Ico.Back, "Close search", tint = colors.foreground) }
        Box(Modifier.weight(1f).height(40.dp).clip(Squircle(16.dp)).background(colors.field).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text("Search this chat", color = colors.muted, fontSize = 15.sp)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, cursorBrush = SolidColor(colors.accent),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.foreground, fontSize = 15.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (canOlder) onOlder() }),
            )
        }
        if (status != null) Text(status, Modifier.padding(start = 10.dp), fontSize = 13.sp, color = colors.muted)
        IconButton(onClick = onOlder, enabled = canOlder) { Icon(Ico.ArrowUp, "Older match", tint = if (canOlder) colors.foreground else colors.muted.copy(alpha = 0.4f)) }
        IconButton(onClick = onNewer, enabled = canNewer) { Icon(Ico.ArrowDown, "Newer match", tint = if (canNewer) colors.foreground else colors.muted.copy(alpha = 0.4f)) }
    }
}

/** The pinned message under the header; tap to go to it. */
@Composable
private fun PinnedBanner(m: Message, onOpen: () -> Unit, onUnpin: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(colors.panel).clickable(onClick = onOpen).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(Ico.Pin, background = colors.chipOn, tint = colors.chipOnInk, size = 34)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Pinned · ${whoSent(m.senderId, m.senderName)}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.accent)
            Text(m.text.orEmpty(), fontSize = 14.sp, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onUnpin) { Icon(Ico.Close, "Unpin message", tint = colors.muted) }
    }
}

/** The other side is typing: their live draft as it grows, or three dots that rise and fall in turn. */
/** "typing…" alone is refreshed this often, as on the laptops. */
private const val TYPING_EVERY_MS = 3_000L

@Composable
private fun TypingBubble(draft: String?) {
    if (!draft.isNullOrBlank()) {
        Text(
            draft,
            Modifier.padding(start = 10.dp, end = 48.dp, bottom = 6.dp).clip(Squircle(6.dp, 20.dp, 20.dp, 20.dp)).background(colors.bubbleIn)
                .animateContentSize().padding(horizontal = 12.dp, vertical = 8.dp),
            style = chatText, color = colors.muted,
        )
        return
    }
    val t = rememberInfiniteTransition(label = "typing")
    val phase by t.animateFloat(0f, 3f, infiniteRepeatable(tween(1050, easing = LinearEasing), RepeatMode.Restart), label = "dots")
    Row(Modifier.padding(start = 10.dp, bottom = 6.dp).clip(Squircle(6.dp, 20.dp, 20.dp, 20.dp)).background(colors.bubbleIn).padding(horizontal = 16.dp, vertical = 14.dp)) {
        for (i in 0..2) {
            val lift = (1f - kotlin.math.abs(phase - i - 0.5f).coerceAtMost(1f))
            Box(Modifier.padding(horizontal = 2.5.dp).offset(y = (-3 * lift).dp).size(7.dp).clip(CircleShape).background(colors.accent.copy(alpha = 0.45f + 0.55f * lift)))
        }
    }
}

/** Where messages are written: attach, the field (with the message being answered), send. */
@Composable
private fun Composer(draft: String, onDraft: (String) -> Unit, replyTo: Message?, onCancelReply: () -> Unit, onAttach: () -> Unit, onSend: () -> Unit) {
    val canSend = draft.isNotBlank()
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(colors.panel).clickable(onClick = onAttach), contentAlignment = Alignment.Center) {
            Icon(Ico.Add, "Attach", tint = colors.foreground)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).clip(Squircle(22.dp)).background(if (colors.dark) colors.field else colors.panel)) {
            replyTo?.let { r ->
                Box(Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp)) {
                    val tint = nameColour(if (r.senderId == "self") "self" else r.senderId)
                    Box(Modifier.clip(Squircle(16.dp)).background(tint.copy(alpha = 0.1f))) {
                        ChatQuote(r.senderId, r.senderName, r.text.orEmpty(), onOwnBubble = false, Modifier.padding(end = 36.dp))
                    }
                    IconButton(onClick = onCancelReply, Modifier.align(Alignment.TopEnd).size(36.dp)) { Icon(Ico.Close, "Cancel reply", Modifier.size(18.dp), tint = colors.muted) }
                }
            }
            Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 11.dp), contentAlignment = Alignment.CenterStart) {
                if (draft.isEmpty()) Text("Type a message", color = colors.muted, style = chatText)
                BasicTextField(
                    draft, onDraft, Modifier.fillMaxWidth(),
                    textStyle = chatText.copy(color = colors.foreground), cursorBrush = SolidColor(colors.accent), maxLines = 6,
                    keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(44.dp).alpha(if (canSend) 1f else 0.4f).clip(CircleShape).background(colors.accentFill).clickable(enabled = canSend, onClick = onSend),
            contentAlignment = Alignment.Center,
        ) { Icon(Ico.SendBold, "Send", Modifier.size(20.dp).offset(x = 1.dp), tint = Color.White) }
    }
}

/** No longer paired: the history stays, the composer gives way to the way back. */
@Composable
private fun UnpairedFooter(name: String, onPairAgain: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(colors.panel).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("You're no longer paired with $name.", fontSize = 14.sp, color = colors.muted)
        FilledAction("Pair again", onClick = onPairAgain)
    }
}
