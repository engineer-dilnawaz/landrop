package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Devices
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.engineerdilnawaz.landrop.LanDropApp
import io.github.engineerdilnawaz.landrop.core.PairView

private enum class Tab(val label: String, val icon: ImageVector) {
    Chats("Chats", Icons.AutoMirrored.Outlined.Chat),
    Devices("Devices", Icons.Outlined.Devices),
    Settings("Settings", Icons.Outlined.Settings),
}

/** Tabs for chats, devices and settings; a chat opens over them. Pairing shows in a sheet over whatever is open. */
@Composable
fun App(app: LanDropApp, route: MutableState<String?>) {
    val node = app.node
    val nav = rememberNavController()
    var tab by rememberSaveable { mutableStateOf(Tab.Chats) }
    val views by node.pairing.views.collectAsStateWithLifecycle()
    val incoming = views.values.filter { it.stage == PairView.Stage.Incoming }

    // A notification's destination.
    LaunchedEffect(route.value) {
        val to = route.value ?: return@LaunchedEffect
        route.value = null
        if (to == "devices") tab = Tab.Devices
        else if (to.startsWith("chat/")) nav.navigate(to) { launchSingleTop = true }
    }

    val openChat = { chatId: String -> nav.navigate("chat/$chatId") { launchSingleTop = true } }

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
                    NavigationBar(containerColor = colors.panel, tonalElevation = androidx.compose.ui.unit.Dp(0f)) {
                        for (t in Tab.entries) {
                            NavigationBarItem(
                                selected = tab == t,
                                onClick = { tab = t },
                                icon = {
                                    // Requests waiting for an answer show on Devices.
                                    if (t == Tab.Devices && incoming.isNotEmpty()) BadgedBox(badge = { Badge { Text("${incoming.size}") } }) { Icon(t.icon, null) }
                                    else Icon(t.icon, null)
                                },
                                label = { Text(t.label) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = colors.chipOn, selectedIconColor = colors.chipOnInk, selectedTextColor = colors.foreground),
                            )
                        }
                    }
                },
            ) { padding ->
                val modifier = Modifier.padding(padding)
                when (tab) {
                    Tab.Chats -> ChatsScreen(node, incoming, openChat, findDevices = { tab = Tab.Devices }, modifier)
                    Tab.Devices -> DevicesScreen(node, incoming, openChat, modifier)
                    Tab.Settings -> SettingsScreen(node, modifier)
                }
            }
        }
        composable("chat/{chatId}") { entry ->
            val chatId = entry.arguments?.getString("chatId") ?: return@composable
            ChatScreen(app, chatId, back = { nav.popBackStack() })
        }
    }

    PairSheet(node, views.values.filter { it.stage != PairView.Stage.Incoming }, openChat)
}
