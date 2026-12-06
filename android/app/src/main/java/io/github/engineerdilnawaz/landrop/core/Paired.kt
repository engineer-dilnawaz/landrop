package io.github.engineerdilnawaz.landrop.core

import io.github.engineerdilnawaz.landrop.crypto.PairCrypto
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/** A signed request from another LANDrop, as it arrived. */
class SignedRequest(val method: String, val path: String, val body: String, val headers: (String) -> String?, val address: String)

/**
 * Chatting with paired devices, as apps/lan-server/src/paired.ts does it. Each side keeps its own copy; this phone's
 * own messages are stored as sent by "self". What the other device must hear waits in the outbox and goes in order,
 * once, whenever it's reachable. Everything travels sealed under the key only the two of them can work out, and
 * every request is signed.
 */
class Paired(
    private val store: Store,
    private val scope: CoroutineScope,
    private val selfName: () -> String,
    private val onMessage: (Message, PairedDevice) -> Unit,
    private val onClip: (Clip) -> Unit,
    private val onUnreachable: (String) -> Unit,
    private val onHistoryAsk: (PairedDevice) -> Unit,
) {
    private val self get() = store.identity
    private val keys = mutableMapOf<String, ByteArray>()
    private fun keyFor(device: PairedDevice) = keys.getOrPut(device.publicKey) { PairCrypto.sharedKey(self, device.publicKey) }
    private fun sealedBody(device: PairedDevice, event: PeerEvent) =
        wire.encodeToString(Sealed(PairCrypto.seal(keyFor(device), wire.encodeToString<PeerEvent>(event).encodeToByteArray(), "landrop-event:${self.id}")))

    /** Someone typing: their live draft if both sides have Live typing on. */
    data class Typist(val draft: String? = null)

    private val _typing = MutableStateFlow<Map<String, Typist>>(emptyMap())
    /** The paired chats whose other person is typing now, by chat id. */
    val typing: StateFlow<Map<String, Typist>> = _typing
    private val typingEnds = mutableMapOf<String, Job>()

    /** Typing news counts for a few seconds, so a device that went quiet (or slept) never stays "typing…". */
    private fun heardTyping(chatId: String, typist: Typist?) {
        typingEnds.remove(chatId)?.cancel()
        _typing.update { if (typist == null) it - chatId else it + (chatId to typist) }
        if (typist != null) typingEnds[chatId] = scope.launch { delay(TYPING_SHOWS_MS); _typing.update { it - chatId } }
    }

    // ---------- Sending ----------

    private val sending = mutableSetOf<String>()

    /** Sends a paired device what's waiting for it, in order, until it's all heard or it can't be reached. */
    private suspend fun flush(id: String) {
        if (!sending.add(id)) return
        try {
            while (true) {
                val device = store.byId(id) ?: return
                val next = store.next(id) ?: return
                // Once unpaired, only the news of it still goes.
                if (device.unpaired && next.event !is PeerEvent.Unpair) return
                val url = device.url ?: return onUnreachable(id)
                val body = sealedBody(device, next.event)
                val status = Net.postSigned(url, Routes.PEER_EVENTS, body, signed("POST", Routes.PEER_EVENTS, body) + (TO_HEADER to device.id), SEND_TIMEOUT_MS)
                // Refused for what it says (not who sent it): dropping it lets the rest through rather than blocking forever.
                // Another device at that address answers 421, so it waits for the right one.
                if (status in 200..299 || status == 400) store.done(next) else return onUnreachable(id)
            }
        } catch (e: Exception) {
            onUnreachable(id)
        } finally {
            sending.remove(id)
        }
    }

    private fun signed(method: String, path: String, body: String) = PairCrypto.signedHeaders(self, method, path, body)

    private fun tell(id: String, event: PeerEvent, messageId: String? = null) {
        store.enqueue(id, event, messageId)
        scope.launch { flush(id) }
    }

    /** What's waiting is tried again every so often, as on the laptops. */
    fun retry() = scope.launch {
        while (isActive) {
            delay(RETRY_MS)
            for (id in store.withNews()) launch { flush(id) }
        }
    }

    /** A paired device was heard, or was just paired: send it what's waiting. */
    fun reachable(id: String) = scope.launch { flush(id) }

    private fun device(chatId: String): PairedDevice =
        store.byId(chatId.removePrefix("pair:")) ?: throw PeerError(404, "Unknown chat")

    fun sendText(chatId: String, text: String, replyToId: String? = null) = scope.launch {
        val device = device(chatId)
        if (device.unpaired) return@launch
        val original = replyToId?.let(store::message)?.takeIf { it.chatId == chatId }
        val replyTo = original?.let { ReplyTo(it.id, it.senderId, it.senderName, (it.text ?: "📄 Attachment").take(120)) }
        val message = Message(UUID.randomUUID().toString(), chatId, "self", selfName(), System.currentTimeMillis(), text, replyTo, delivered = false)
        store.addMessage(message)
        // On the wire, "self" is this phone's long-term id, which is who the other device knows.
        val wireReply = replyTo?.let { if (it.senderId == "self") it.copy(senderId = self.id) else it }
        tell(
            device.id,
            PeerEvent.Message(
                PeerMessage(
                    id = message.id, chatId = pairChatId(self.id), createdAt = message.createdAt, text = text, replyTo = wireReply,
                    vouch = PairCrypto.vouch(self.ownMessageKey, message.id, message.createdAt, text, null),
                ),
            ),
            message.id,
        )
    }

    /**
     * Tells the other side this phone is typing (or stopped), with the draft when Live typing is on. It goes at once,
     * never queued: late news of typing is wrong news.
     */
    fun sendTyping(chatId: String, typing: Boolean, draft: String?) = scope.launch {
        val device = device(chatId)
        val url = device.url ?: return@launch
        if (device.unpaired) return@launch
        val body = sealedBody(device, PeerEvent.Typing(typing, draft?.takeLast(MAX_LIVE_DRAFT)))
        try {
            Net.postSigned(url, Routes.PEER_EVENTS, body, signed("POST", Routes.PEER_EVENTS, body) + (TO_HEADER to device.id), TYPING_TIMEOUT_MS)
        } catch (_: Exception) {}
    }

    /** This person read the chat up to its newest message: the other side's ticks turn. */
    fun read(chatId: String) = scope.launch {
        val device = device(chatId)
        val upTo = store.messages(chatId).lastOrNull { it.senderId != "self" }?.createdAt ?: return@launch
        if (upTo <= store.readUpTo(chatId, "self")) return@launch
        store.markRead(chatId, "self", upTo)
        if (!device.unpaired) tell(device.id, PeerEvent.Read(pairChatId(self.id), upTo))
    }

    // ---------- Clipboard ----------

    private val _copies = MutableStateFlow<Map<String, List<Pair<String, Long>>>>(emptyMap())
    /** Who copied this phone's clips, by clip id: (device id, when). Kept while the app runs, as on the laptops. */
    val copies: StateFlow<Map<String, List<Pair<String, Long>>>> = _copies

    /** This phone shares text: every paired device gets it, now or when it's back. */
    fun shareClip(text: String) = scope.launch {
        val clip = Clip(UUID.randomUUID().toString(), text, System.currentTimeMillis(), "self")
        store.addClip(clip)
        for (d in store.paired()) if (!d.unpaired) tell(d.id, PeerEvent.ClipShare(WireClip(clip.id, clip.text, clip.at)))
    }

    /** Takes a clip away: this phone's own goes from every paired device; another's only from here. */
    fun unshareClip(clip: Clip) = scope.launch {
        store.removeClip(clip.id, clip.deviceId)
        if (clip.deviceId == "self") for (d in store.paired()) if (!d.unpaired) tell(d.id, PeerEvent.ClipUnshare(clip.id))
    }

    /** This phone's user copied a paired device's clip: that device hears so. */
    fun copiedClip(clip: Clip) = scope.launch {
        val device = store.byId(clip.deviceId)?.takeIf { !it.unpaired } ?: return@launch
        tell(device.id, PeerEvent.ClipCopied(clip.id, System.currentTimeMillis()))
    }

    /** Deleted for both: only this phone's own. */
    fun deleteForBoth(messageId: String) = scope.launch {
        val message = store.message(messageId) ?: return@launch
        if (message.senderId != "self") return@launch
        store.deleteMessage(messageId)
        tell(device(message.chatId).id, PeerEvent.Delete(messageId))
    }

    fun unpair(id: String) = scope.launch {
        store.unpair(id)
        tell(id, PeerEvent.Unpair)
    }

    // ---------- History ----------

    /** This phone's own request for a paired device's copy of the chat, kept so a restart mid-way carries on. */
    @Serializable data class Asked(val requestId: String, val got: Int = 0, val total: Int? = null, val restored: Int = 0)

    /** A paired device asking for this phone's copy of the chat, waiting for this phone's person to allow it. */
    @Serializable data class HistoryAsk(val requestId: String, val deviceId: String, val name: String, val total: Int, val at: Long)

    /** How this phone's own request ended, for a toast. */
    data class HistoryNews(val text: String, val alert: Boolean)

    private val _asks = MutableStateFlow<Map<String, HistoryAsk>>(emptyMap())
    /** Requests for this phone's copy of a chat, by who asked. Kept, unlike on the laptops: Android ends apps at will. */
    val asks: StateFlow<Map<String, HistoryAsk>> = _asks

    private fun keepAsks(asks: Map<String, HistoryAsk>) {
        _asks.value = asks
        store.setSetting("history_asks", wire.encodeToString(asks.values.toList()))
    }

    /** Requests still waiting from before the app last ended. */
    fun loadAsks() {
        _asks.value = store.setting("history_asks")?.let { runCatching { wire.decodeFromString<List<HistoryAsk>>(it) }.getOrNull() }.orEmpty().associateBy { it.deviceId }
    }

    private val _historyNews = MutableSharedFlow<HistoryNews>(extraBufferCapacity = 8)
    val historyNews: SharedFlow<HistoryNews> = _historyNews

    /** The request this phone is waiting on from that device, if any. */
    fun asked(deviceId: String): Asked? =
        store.setting("history_asked:$deviceId")?.let { runCatching { wire.decodeFromString(Asked.serializer(), it) }.getOrNull() }

    private fun setAsked(deviceId: String, asked: Asked?) {
        if (asked == null) store.clearSetting("history_asked:$deviceId")
        else store.setSetting("history_asked:$deviceId", wire.encodeToString(Asked.serializer(), asked))
    }

    /**
     * This phone's person asks a paired device for its copy of the chat; one request at a time. Messages only: files
     * between devices aren't built on this phone yet, so it never asks for them (and never gives them).
     */
    fun askHistory(chatId: String) = scope.launch {
        val device = device(chatId)
        if (device.unpaired) return@launch
        val requestId = UUID.randomUUID().toString()
        setAsked(device.id, Asked(requestId))
        tell(device.id, PeerEvent.HistoryRequest(requestId, wantFiles = false))
    }

    /** Stops waiting for a history this phone asked for; anything that still comes for that request is ignored. */
    fun stopWaiting(chatId: String) = scope.launch { setAsked(device(chatId).id, null) }

    /** What a history gives: the chat's text messages as the other side will store them. */
    private fun givable(device: PairedDevice): List<HistoryMessage> {
        val chatId = pairChatId(device.id)
        val vouches = store.vouches(chatId)
        val theirId = { id: String? -> if (id == "self") self.id else id }
        return store.messages(chatId).mapNotNull { m ->
            val text = m.text?.takeIf { it.isNotEmpty() && it.length <= MAX_TEXT_LENGTH } ?: return@mapNotNull null
            HistoryMessage(
                id = m.id, senderId = theirId(m.senderId)!!, createdAt = m.createdAt, text = text,
                replyTo = m.replyTo?.let { it.copy(senderId = theirId(it.senderId)) },
                // Their own messages go back with their word that they sent them.
                vouch = if (m.senderId == device.id) vouches[m.id] else null,
            )
        }
    }

    /** This phone's person allowed or declined a paired device's request; allowed, the chat goes in parts, oldest first. */
    fun answerHistory(deviceId: String, requestId: String, allowed: Boolean) = scope.launch {
        if (_asks.value[deviceId]?.requestId != requestId) return@launch
        keepAsks(_asks.value - deviceId)
        val device = store.byId(deviceId)?.takeIf { !it.unpaired } ?: return@launch
        if (!allowed) return@launch tell(device.id, PeerEvent.HistoryAnswer(requestId, allowed = false))
        val messages = givable(device)
        tell(device.id, PeerEvent.HistoryAnswer(requestId, allowed = true, total = messages.size, bytes = 0, files = 0))
        // Each part waits in the outbox, so a restart on either side carries on where it stopped. Measured in bytes,
        // the way the laptops limit what they take in.
        var batch = mutableListOf<HistoryMessage>()
        var size = 0
        messages.forEachIndexed { i, m ->
            val bytes = wire.encodeToString(HistoryMessage.serializer(), m).encodeToByteArray().size
            if (batch.isNotEmpty() && size + bytes > HISTORY_BATCH_BYTES) {
                tell(device.id, PeerEvent.HistoryBatch(requestId, batch, done = false))
                batch = mutableListOf()
                size = 0
            }
            batch += m
            size += bytes
            val last = i == messages.lastIndex
            if (last || batch.size == HISTORY_BATCH) {
                tell(device.id, PeerEvent.HistoryBatch(requestId, batch, done = last))
                batch = mutableListOf()
                size = 0
            }
        }
    }

    /** Merges part of a history by id: what's already here stays as it is, so asking twice doubles nothing. */
    private fun merge(device: PairedDevice, messages: List<HistoryMessage>): Int {
        val chatId = pairChatId(device.id)
        val ours = { id: String? -> if (id == self.id) "self" else id }
        var restored = 0
        for (m in messages) {
            val senderId = ours(m.senderId)
            // Only the two of them talk in this chat.
            if (senderId != "self" && senderId != device.id) continue
            // Files come in the next version; a message with only a file has nothing to show yet.
            val text = m.text?.takeIf { it.isNotEmpty() && it.length <= MAX_TEXT_LENGTH } ?: continue
            if (!UUID_PATTERN.matches(m.id) || m.createdAt < 0) continue
            // Given back as this phone's own: only if this phone's word that it sent it checks.
            if (senderId == "self" && m.vouch != PairCrypto.vouch(self.ownMessageKey, m.id, m.createdAt, text, m.attachment?.sha256 ?: m.fileSha256)) continue
            val replyTo = m.replyTo?.let { it.copy(senderId = ours(it.senderId)) }
            val message = Message(m.id, chatId, senderId, if (senderId == "self") selfName() else device.name, m.createdAt, text, replyTo, delivered = true)
            if (store.addMessage(message, m.vouch.takeIf { senderId != "self" })) restored++
        }
        return restored
    }

    private fun historyNews(text: String, alert: Boolean = false) = _historyNews.tryEmit(HistoryNews(text, alert))

    // ---------- Receiving ----------

    /** The paired device a request comes from, proven by its signature over this exact request, heard only once. */
    private fun fromPaired(r: SignedRequest): PairedDevice {
        val id = r.headers("authorization")?.takeIf { it.startsWith("Peer ") }?.removePrefix("Peer ")
        val device = id?.let(store::byId)
        val at = r.headers("x-landrop-at")?.toLongOrNull()
        val nonce = r.headers("x-landrop-nonce") ?: ""
        val signature = r.headers("x-landrop-sig") ?: ""
        if (
            device == null || device.unpaired || at == null || Math.abs(System.currentTimeMillis() - at) > MAX_CLOCK_SKEW_MS || nonce.isEmpty() ||
            !PairCrypto.verify(device.publicKey, r.method, r.path, r.body, at, nonce, signature) || !store.rememberNonce(nonce, at, MAX_CLOCK_SKEW_MS)
        ) throw PeerError(401, "Not a paired device")
        // It's there now, at the address it wrote from (a loopback address is never another device).
        val url = device.url?.let(java.net.URI::create)
        if (url != null && url.host != r.address && !isLoopback(r.address)) store.seen(device.id, "http://${r.address}:${url.port}")
        return device
    }

    fun receive(r: SignedRequest) {
        // Meant for another device that used to be at this address: say so, and the sender keeps it for that one.
        if (r.headers(TO_HEADER) != self.id) throw PeerError(421, "Not this device")
        val device = fromPaired(r)
        val event = try {
            val sealed = wire.decodeFromString(Sealed.serializer(), r.body).sealed
            wire.decodeFromString<PeerEvent>(PairCrypto.open(keyFor(device), sealed, "landrop-event:${device.id}").decodeToString())
        } catch (e: Exception) {
            throw PeerError(400, "Not sealed for this device, or unknown news")
        }
        val chatId = pairChatId(device.id)
        when (event) {
            is PeerEvent.Message -> {
                val m = event.message
                // Files come in the next version; a message with only a file has nothing to show yet.
                if (m.text == null) return
                val replyTo = m.replyTo?.let { if (it.senderId == self.id) it.copy(senderId = "self") else it }
                val message = Message(m.id, chatId, device.id, device.name, m.createdAt, m.text, replyTo, delivered = true)
                if (store.addMessage(message, m.vouch)) {
                    heardTyping(chatId, null)
                    onMessage(message, device)
                }
            }
            is PeerEvent.Delete -> store.message(event.messageId)?.takeIf { it.chatId == chatId && it.senderId == device.id }?.let { store.deleteMessage(it.id) }
            is PeerEvent.Read -> store.markRead(chatId, device.id, event.upTo)
            // Their draft shows only if this phone has Live typing on too.
            is PeerEvent.Typing -> heardTyping(chatId, if (event.typing) Typist(event.draft?.takeIf { store.switch("live_typing", false) }) else null)
            is PeerEvent.ClipShare -> Clip(event.clip.id, event.clip.text, event.clip.at, device.id).let { if (store.addClip(it)) onClip(it) }
            is PeerEvent.ClipUnshare -> store.removeClip(event.id, device.id)
            is PeerEvent.ClipCopied -> _copies.update { it + (event.id to (it[event.id].orEmpty() + (device.id to event.at))) }
            PeerEvent.Unpair -> store.unpair(device.id)
            // Nothing is sent until this phone's person allows it, from Notifications.
            is PeerEvent.HistoryRequest -> {
                keepAsks(_asks.value + (device.id to HistoryAsk(event.requestId, device.id, device.name, givable(device).size, System.currentTimeMillis())))
                onHistoryAsk(device)
            }
            // Only answers and parts of the request this phone is waiting on from that device count.
            is PeerEvent.HistoryAnswer -> {
                val asked = asked(device.id)?.takeIf { it.requestId == event.requestId } ?: return
                val total = event.total ?: 0
                if (!event.allowed || total == 0) {
                    setAsked(device.id, null)
                    if (event.allowed) historyNews("${device.name} has no history to send")
                    else historyNews("${device.name} declined to send your history", alert = true)
                } else setAsked(device.id, asked.copy(total = total))
            }
            is PeerEvent.HistoryBatch -> {
                val asked = asked(device.id)?.takeIf { it.requestId == event.requestId } ?: return
                if (event.messages.size > HISTORY_BATCH) return
                val restored = asked.restored + merge(device, event.messages)
                if (event.done) {
                    setAsked(device.id, null)
                    historyNews(if (restored > 0) "${count(restored)} restored" else "Nothing was missing here, so nothing new was added")
                } else setAsked(device.id, asked.copy(got = asked.got + event.messages.size, restored = restored))
            }
        }
    }

    companion object {
        private const val TO_HEADER = "x-landrop-to"
        private const val MAX_CLOCK_SKEW_MS = 2 * 60 * 1000L
        private const val RETRY_MS = 15_000L
        private const val SEND_TIMEOUT_MS = 10_000L
        private const val TYPING_TIMEOUT_MS = 3_000L
        /** How long "typing…" shows after the last word of it, as on the laptops. */
        private const val TYPING_SHOWS_MS = 6_000L
        const val MAX_LIVE_DRAFT = 300
        /** A history goes in parts of at most this many messages and about this many bytes, as on the laptops. */
        private const val HISTORY_BATCH = 200
        private const val HISTORY_BATCH_BYTES = 512 * 1024
        /** The laptops' MAX_TEXT_LENGTH: a longer message would be refused there. */
        private const val MAX_TEXT_LENGTH = 64 * 1024
        private val UUID_PATTERN = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
        private fun count(n: Int) = if (n == 1) "1 message" else "$n messages"
    }
}
