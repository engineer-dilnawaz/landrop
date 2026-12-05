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
    private val _port = MutableStateFlow(0)
    val port: StateFlow<Int> = _port

    /** What this phone is called to others: the name set in LANDrop, or the phone's own. */
    fun selfName(): String = store.name()
        ?: Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() }
        ?: Build.MODEL

    val pairing = Pairing(
        store, scope,
        heard = { discovery.heard.value[it] },
        selfName = ::selfName,
        port = { _port.value },
        onPaired = { paired.reachable(it.id) },
        onIncoming = notify::pairRequest,
    )
    val paired = Paired(
        store, scope,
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
    )
    private val server = PeerServer(loop, pairing, paired) {
        Health(ok = true, protocolVersion = PROTOCOL_VERSION, host = selfName(), id = store.identity.id)
    }

    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            _port.value = server.start()
            announce()
            discovery.start()
            pairing.watch()
            paired.retry()
        }
        // A paired device heard (again, or somewhere new): keep where it is, and send it what's waiting.
        scope.launch {
            var before = emptyMap<String, Seen>()
            discovery.heard.collect { now ->
                for ((id, seen) in now) {
                    if (before[id] == seen) continue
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
        if (_port.value > 0) discovery.announce(store.identity.id, selfName(), _port.value)
    }

    fun rename(name: String) = scope.launch {
        store.setName(name.trim())
        announce()
    }

    /**
     * Adds a LANDrop by its address, for a Wi-Fi where Bonjour isn't heard (and the emulator, which can't hear it).
     * True when one answered there.
     */
    suspend fun addByAddress(address: String): Boolean = withContext(loop) {
        val url = if (address.startsWith("http")) address.trimEnd('/') else "http://${address.trim()}".let { if (Regex(":\\d+$").containsMatchIn(it)) it else "$it:4545" }
        val health = Net.health(url, 3_000) ?: return@withContext false
        val id = health.id ?: return@withContext false
        discovery.hear(Seen(id, health.host.removeSuffix(".local"), url, health.protocolVersion, null))
        true
    }

    /** Everything the Devices screen lists: LANDrops here now, and paired ones here or away. */
    val devices = combine(discovery.heard, store.changes) { heard, _ -> heard to store.paired() }
}

/** How this phone tells its person about news while they're elsewhere. */
interface Notifier {
    fun message(message: Message, from: PairedDevice)
    fun pairRequest(view: PairView)
}
