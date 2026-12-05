package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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

enum class Tab(val label: String, val icon: ImageVector, val active: ImageVector) {
    Chats("Chats", Icons.AutoMirrored.Outlined.Chat, Icons.AutoMirrored.Filled.Chat),
    Devices("Devices", Icons.Outlined.Devices, Icons.Filled.Devices),
    Clipboard("Clipboard", Icons.Outlined.ContentPaste, Icons.Filled.ContentPaste),
    Notifications("Notifications", Icons.Outlined.Notifications, Icons.Filled.Notifications),
    Settings("Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
}

/** Where a screen can send the person: the tabs, a chat, its files, a settings page. */
class Go(private val nav: NavHostController, private val setTab: (Tab) -> Unit) {
    fun tab(tab: Tab) = setTab(tab)
    fun chat(chatId: String) = nav.navigate("chat/$chatId") { launchSingleTop = true }
    fun files(chatId: String) = nav.navigate("files/$chatId") { launchSingleTop = true }
    fun settings(page: String) = nav.navigate("settings/$page") { launchSingleTop = true }
    fun back() = nav.popBackStack()
}

/** Five tabs like the laptop's (Chats, Devices, Clipboard, Notifications, Settings); chats and pages open over them. */
@Composable
fun App(app: LanDropApp, route: MutableState<String?>) {
    val node = app.node
    val nav = rememberNavController()
    var tab by rememberSaveable { mutableStateOf(Tab.Chats) }
    val go = remember(nav) { Go(nav) { tab = it } }
    val toaster = remember { Toaster() }
    val views by node.pairing.views.collectAsStateWithLifecycle()
    val incoming = views.values.filter { it.stage == PairView.Stage.Incoming }
    val unread = query(node, 0) { node.store.paired().sumOf { node.store.unread(pairChatId(it.id)) } }

    // A notification's destination.
    LaunchedEffect(route.value) {
        val to = route.value ?: return@LaunchedEffect
        route.value = null
        when {
            to == "devices" -> tab = Tab.Devices
            to == "notifications" -> tab = Tab.Notifications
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
                    Scaffold(
                        containerColor = colors.panel,
                        bottomBar = {
                            NavigationBar(containerColor = colors.panel, tonalElevation = 0.dp) {
                                for (t in Tab.entries) {
                                    val badge = when (t) { Tab.Chats -> unread; Tab.Notifications -> incoming.size; else -> 0 }
                                    NavigationBarItem(
                                        selected = tab == t,
                                        onClick = { tab = t },
                                        icon = {
                                            val icon = if (tab == t) t.active else t.icon
                                            if (badge > 0) BadgedBox(badge = { Badge(containerColor = colors.accentFill, contentColor = Color.White) { Text(if (badge > 99) "99+" else "$badge") } }) { Icon(icon, null) }
                                            else Icon(icon, null)
                                        },
                                        label = { Text(t.label, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                                        colors = NavigationBarItemDefaults.colors(
                                            indicatorColor = colors.chipOn, selectedIconColor = colors.chipOnInk, selectedTextColor = colors.foreground,
                                            unselectedIconColor = colors.muted, unselectedTextColor = colors.muted,
                                        ),
                                    )
                                }
                            }
                        },
                    ) { padding ->
                        val modifier = Modifier.padding(padding)
                        when (tab) {
                            Tab.Chats -> ChatsScreen(node, incoming, go, modifier)
                            Tab.Devices -> DevicesScreen(node, incoming, go, modifier)
                            Tab.Clipboard -> ClipboardScreen(node, go, modifier)
                            Tab.Notifications -> NotificationsScreen(node, incoming, go, modifier)
                            Tab.Settings -> SettingsScreen(node, go, modifier)
                        }
                    }
                }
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
            ToastHost(toaster)
        }
    }
}
