package io.github.engineerdilnawaz.landrop.core

import android.content.Context
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * This phone as a LANDrop: its store, its server, Bonjour, pairing and paired chats, wired together and started once
 * per process. The phone's counterpart of a laptop's startHost.
 */
class Node(private val context: Context, private val notify: Notifier) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val loop = Dispatchers.IO.limitedParallelism(1)
    val scope = CoroutineScope(SupervisorJob() + loop)
    val store = Store(context)
    val discovery = Discovery(context)
    val avatars = Avatars(context)
    /** On a VPN, devices stop finding each other: the app says so, wherever you are in it. */
    val vpn = VpnWatch(context)
    private val _port = MutableStateFlow(0)
    val port: StateFlow<Int> = _port

    /** What this phone is called to others: the name set in LANDrop, or the phone's own. */
    fun selfName(): String = store.name()
        ?: Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() }
        ?: Build.MODEL

    /** What happened, for the Notifications list: kept across restarts. */
    val notes = NoteLog(store)

    val pairing = Pairing(
        store, scope,
        heard = { discovery.heard.value[it] },
        selfName = ::selfName,
        port = { _port.value },
        onPaired = { paired.reachable(it.id) },
        onIncoming = notify::pairRequest,
        log = notes,
        onAnswered = notify::pairAnswered,
    )
    val paired = Paired(
        context, store, scope,
        selfName = ::selfName,
        onMessage = notify::message,
        // What a paired device shares lands on this phone's clipboard, ready to paste.
        onClip = { clip ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                context.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("LANDrop", clip.text))
            }
        },
        onUnreachable = {},
        onHistoryAsk = notify::historyRequest,
        onHistoryAnswer = notify::historyAnswer,
        onUnpaired = notify::unpaired,
        log = notes,
    )
    /** The Wi-Fi Lounge: the public channel this phone shares with every LANDrop on this Wi-Fi. */
    val lounge = Lounge(
        store, scope,
        selfName = ::selfName,
        peers = { discovery.heard.value.values },
        onMessage = notify::loungeMessage,
    )
    private val server = PeerServer(
        loop, pairing, paired, lounge,
        health = { Health(ok = true, protocolVersion = PROTOCOL_VERSION, host = selfName(), id = store.identity.id, name = selfName(), face = store.identity.id, avatarAt = photoVersion()) },
        photo = { avatars.served(store.setting("avatar")) },
    )

    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch(Dispatchers.IO) { avatars.load() }
        scope.launch {
            paired.loadAsks()
            _port.value = server.start()
            announce()
            discovery.start()
            pairing.watch()
            paired.retry()
            paired.resumeFiles()
        }
        vpn.start()
        // A VPN coming on is the usual reason devices stop finding each other, so it's worth saying out loud.
        scope.launch { vpn.on.collect { if (it) notify.vpnOn() } }
        // Bonjour isn't heard on every Wi-Fi (nor in the emulator): a paired device that answers at its last address is here too.
        scope.launch {
            val probed = mutableSetOf<String>()
            while (true) {
                for (d in store.paired()) {
                    if (d.unpaired) continue
                    val heard = discovery.heard.value[d.id]
                    // Heard over Bonjour: Bonjour says when it's gone, and what it looks like.
                    if (heard != null && d.id !in probed) continue
                    val url = heard?.url ?: d.url ?: continue
                    launch {
                        val health = Net.health(url, 3_000)
                        if (health?.id == d.id) {
                            // Its name and face from its answer, as Bonjour would have told them, so it looks the same here as on its own screen.
                            val seen = Seen(d.id, health.name ?: d.name, url, health.protocolVersion, health.face, health.avatarAt)
                            val now = discovery.heard.value[d.id]
                            if (now == null || (d.id in probed && now != seen)) {
                                probed += d.id
                                discovery.hear(seen)
                            }
                        } else if (probed.remove(d.id)) discovery.gone(d.id)
                    }
                }
                kotlinx.coroutines.delay(15_000)
            }
        }
        // A paired device heard (again, or somewhere new): keep where it is, and send it what's waiting.
        scope.launch {
            var before = emptyMap<String, Seen>()
            discovery.heard.collect { now ->
                // Every LANDrop here is followed, so its Lounge reaches this phone even when it can't reach back.
                lounge.follow(now)
                for ((id, seen) in now) {
                    if (before[id] == seen) continue
                    // A LANDrop just found, or found somewhere new: catch up on what the Lounge said while it wasn't heard.
                    if (before[id]?.url != seen.url) lounge.catchUp(seen.url)
                    // Its photo, fetched once per version it announces. Heard over Bonjour (whose TXT always
                    // carries a face seed) without one: it went back to its default face.
                    if (seen.photo != null) scope.launch { avatars.fetch(id, seen.url, seen.photo) }
                    else if (seen.face != null) avatars.forget(id)
                    val device = store.byId(id) ?: continue
                    store.seen(id, seen.url, seen.face)
                    store.rename(id, seen.name)
                    paired.reachable(device.id)
                }
                before = now
            }
        }
    }

    fun announce() {
        if (_port.value > 0) discovery.announce(store.identity.id, selfName(), _port.value, photoVersion())
    }

    /** When this phone's photo last changed, announced so others fetch it again; null while it has the default face. */
    private fun photoVersion(): Long? =
        if (avatars.hasOwn() || store.setting("avatar") != null) store.setting("avatar_at")?.toLongOrNull() ?: 1 else null

    /** One of the animals becomes this phone's face, in place of any photo. */
    fun pickAvatar(id: String) = scope.launch {
        avatars.removeOwn()
        store.setSetting("avatar", id)
        store.setSetting("avatar_at", System.currentTimeMillis().toString())
        announce()
    }

    /** The person's own photo becomes this phone's face. False when the image couldn't be read. */
    suspend fun usePhoto(uri: android.net.Uri): Boolean {
        if (!avatars.setOwn(uri)) return false
        withContext(loop) {
            store.clearSetting("avatar")
            store.setSetting("avatar_at", System.currentTimeMillis().toString())
            announce()
        }
        return true
    }

    /** Back to the face this phone's id picks. */
    fun removePhoto() = scope.launch {
        avatars.removeOwn()
        store.clearSetting("avatar")
        store.clearSetting("avatar_at")
        announce()
    }

    fun rename(name: String) = scope.launch {
        store.setName(name.trim())
        announce()
    }

    /**
     * Adds a LANDrop by its address, for a Wi-Fi where Bonjour isn't heard (and the emulator, which can't hear it).
     * The id of the one that answered there, or null when none did.
     */
    suspend fun addByAddress(address: String): String? = withContext(loop) {
        val url = if (address.startsWith("http")) address.trimEnd('/') else "http://${address.trim()}".let { if (Regex(":\\d+$").containsMatchIn(it)) it else "$it:4545" }
        val health = Net.health(url, 3_000) ?: return@withContext null
        val id = health.id ?: return@withContext null
        discovery.hear(Seen(id, health.host.removeSuffix(".local"), url, health.protocolVersion, null))
        id
    }

    /**
     * This phone's own address on the Wi-Fi, like http://192.168.0.42:4545, for another device to join it by: the
     * first private IPv4 address of an interface that's up, Wi-Fi first. Null while the server isn't up or there's
     * no such network.
     */
    fun address(): String? {
        val port = _port.value.takeIf { it > 0 } ?: return null
        val ip = java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .sortedByDescending { it.name.startsWith("wlan") }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress } ?: return null
        return "http://${ip.hostAddress}:$port"
    }

    /** Everything the Devices screen lists: LANDrops here now, and paired ones here or away. */
    val devices = combine(discovery.heard, store.changes) { heard, _ -> heard to store.paired() }
}

/** How this phone tells its person about news while they're elsewhere. */
interface Notifier {
    /** A VPN came on: devices may stop finding each other while it is. */
    fun vpnOn()
    fun message(message: Message, from: PairedDevice)
    /** Someone said something in the Wi-Fi Lounge, which belongs to no device. */
    fun loungeMessage(message: Message)
    fun pairRequest(view: PairView)
    /** A pairing request to this phone was answered or ended: its notification says how. */
    fun pairAnswered(requestId: String, name: String, kind: NoteKind)
    fun historyRequest(from: PairedDevice)
    /** A device answered the history this phone asked for: declined, had none, or finished sending. */
    fun historyAnswer(from: PairedDevice, text: String)
    /** A paired device unpaired from this phone. */
    fun unpaired(from: PairedDevice)
}
