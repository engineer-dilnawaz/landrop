package io.github.engineerdilnawaz.landrop.core

import io.github.engineerdilnawaz.landrop.crypto.PairCrypto
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
    }
}
