package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import io.github.engineerdilnawaz.landrop.core.captureClipboard
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.engineerdilnawaz.landrop.LanDropApp
import io.github.engineerdilnawaz.landrop.core.PairView
import io.github.engineerdilnawaz.landrop.core.pairChatId

enum class Tab(val label: String) { Chats("Chats"), Devices("Devices"), Clipboard("Clipboard") }

/** A tab's icon: Iconsax Linear, or Bold when it's the open tab. */
@Composable
private fun Tab.icon(on: Boolean): ImageVector = when (this) {
    Tab.Chats -> if (on) Ico.ChatsBold else Ico.Chats
    Tab.Devices -> if (on) Ico.DevicesBold else Ico.Devices
    Tab.Clipboard -> if (on) Ico.ClipboardBold else Ico.Clipboard
}

/** Where a screen can send the person: the tabs, a chat, its files, notifications, settings. */
@Stable
class Go(private val nav: NavHostController, private val setTab: (Tab) -> Unit) {
    /** Notifications waiting to be seen, for the bell's badge. */
    var alerts by mutableIntStateOf(0)

    fun tab(tab: Tab) = setTab(tab)
    fun chat(chatId: String) = nav.navigate("chat/$chatId") { launchSingleTop = true }
    fun files(chatId: String) = nav.navigate("files/$chatId") { launchSingleTop = true }
    fun notifications() = nav.navigate("notifications") { launchSingleTop = true }
    fun settings(page: String? = null) = nav.navigate(if (page == null) "settings" else "settings/$page") { launchSingleTop = true }
    fun back() = nav.popBackStack()
}

/** Room at the foot of a tab's list, so its last row scrolls clear of the floating tab bar. */
val BarSpace = 112.dp

/** Three tabs in a floating pill (Chats, Devices, Clipboard); notifications and settings open from the header, chats and pages over everything. */
@Composable
fun App(app: LanDropApp, route: MutableState<String?>) {
    val node = app.node
    val nav = rememberNavController()
    var tab by rememberSaveable { mutableStateOf(Tab.Chats) }
    val go = remember(nav) { Go(nav) { tab = it } }
    val toaster = remember { Toaster() }
    val views by node.pairing.views.collectAsStateWithLifecycle()
    val incoming = views.values.filter { it.stage == PairView.Stage.Incoming }
    val asks by node.paired.asks.collectAsStateWithLifecycle()
    go.alerts = incoming.size + asks.size
    val unread = query(node, 0) { node.store.paired().sumOf { node.store.unread(pairChatId(it.id)) } }

    // What this phone copies is noted for the Clipboard tab: on coming to the front, and while open.
    val context = androidx.compose.ui.platform.LocalContext.current
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) { if (focused) node.scope.launch(Dispatchers.IO) { captureClipboard(context, node.store) } }
    DisposableEffect(Unit) {
        val manager = context.getSystemService(android.content.ClipboardManager::class.java)
        val listener = android.content.ClipboardManager.OnPrimaryClipChangedListener { node.scope.launch(Dispatchers.IO) { captureClipboard(context, node.store) } }
        manager.addPrimaryClipChangedListener(listener)
        onDispose { manager.removePrimaryClipChangedListener(listener) }
    }

    // How a history this phone asked for ended.
    LaunchedEffect(Unit) { node.paired.historyNews.collect { toaster.show(it.text, alert = it.alert) } }

    // A notification's destination.
    LaunchedEffect(route.value) {
        val to = route.value ?: return@LaunchedEffect
        route.value = null
        when {
            to == "devices" -> tab = Tab.Devices
            to == "notifications" -> go.notifications()
            to.startsWith("chat/") -> nav.navigate(to) { launchSingleTop = true }
        }
    }

    CompositionLocalProvider(LocalToaster provides toaster) {
        Box(Modifier.fillMaxSize().background(colors.panel)) {
            NavHost(
                nav, startDestination = "home",
                enterTransition = { slideInHorizontally { it / 4 } + fadeIn() },
                exitTransition = { fadeOut() },
                popEnterTransition = { fadeIn() },
                popExitTransition = { slideOutHorizontally { it / 4 } + fadeOut() },
            ) {
                composable("home") {
                    Box(Modifier.fillMaxSize()) {
                        when (tab) {
                            Tab.Chats -> ChatsScreen(node, incoming, go, Modifier)
                            Tab.Devices -> DevicesScreen(node, incoming, go, Modifier)
                            Tab.Clipboard -> ClipboardScreen(node, go, Modifier)
                        }
                        TabBar(tab, unread, Modifier.align(Alignment.BottomCenter)) { tab = it }
                    }
                }
                composable("notifications") { NotificationsScreen(node, incoming, asks.values.toList(), go) }
                composable("settings") { SettingsScreen(node, go) }
                composable("chat/{chatId}") { entry ->
                    val chatId = entry.arguments?.getString("chatId") ?: return@composable
                    ChatScreen(app, chatId, go)
                }
                composable("files/{chatId}") { entry ->
                    val chatId = entry.arguments?.getString("chatId") ?: return@composable
                    ChatFilesScreen(node, chatId, go)
                }
                composable("settings/{page}") { entry ->
                    val page = entry.arguments?.getString("page") ?: return@composable
                    SettingsPage(node, page, go)
                }
            }

            PairSheet(node, views.values.filter { it.stage != PairView.Stage.Incoming }, go::chat)
            ToastHost(toaster, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * The tabs: a floating light pill; the open one widens into a soft accent pill with its icon and name in the
 * accent's ink, darkened a touch in light mode so it reads at 4.5:1 or more on every accent.
 */
@Composable
private fun TabBar(tab: Tab, unread: Int, modifier: Modifier, onTab: (Tab) -> Unit) {
    val ink = if (colors.dark) colors.chipOnInk else lerp(colors.chipOnInk, Color.Black, 0.15f)
    Row(
        modifier.navigationBarsPadding().padding(bottom = 16.dp).clip(Pill).background(colors.field).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (t in Tab.entries) {
            val on = t == tab
            val fill by animateColorAsState(if (on) colors.accent.copy(alpha = 0.12f) else Color.Transparent, label = "tab")
            Row(
                Modifier.height(48.dp).clip(Pill).background(fill).clickable { onTab(t) }.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                    .padding(horizontal = if (on) 18.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Icon(t.icon(on), t.label, Modifier.size(22.dp), tint = if (on) ink else colors.muted)
                    // Unread chats: a dot on Chats when it isn't the open tab.
                    if (t == Tab.Chats && unread > 0 && !on) {
                        Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-3).dp).size(10.dp).clip(CircleShape).background(colors.field).padding(1.5.dp).clip(CircleShape).background(colors.accent))
                    }
                }
                if (on) {
                    Spacer(Modifier.width(8.dp))
                    Text(t.label, color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

/** The Chats tab's header: this phone's avatar on the left opens Settings, the bell on the right opens notifications. */
@Composable
fun HomeHeader(node: io.github.engineerdilnawaz.landrop.core.Node, go: Go, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(colors.panel).statusBarsPadding().height(64.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { go.settings() }, contentAlignment = Alignment.Center) {
            SelfAvatar(node, 38.dp)
        }
        Spacer(Modifier.weight(1f))
        actions()
        IconButton(onClick = go::notifications) {
            BadgedBox(badge = { if (go.alerts > 0) Badge(containerColor = colors.accentFill, contentColor = Color.White) { Text("${go.alerts}") } }) {
                Icon(Ico.Bell, "Notifications", tint = colors.foreground)
            }
        }
    }
}
