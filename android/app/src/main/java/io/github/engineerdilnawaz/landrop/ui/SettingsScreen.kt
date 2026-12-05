package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.Node

/** Settings: this phone's profile on top, then a page for each kind of setting, like the laptop's. */
@Composable
fun SettingsScreen(node: Node, go: Go, modifier: Modifier = Modifier) {
    val name = query(node, "") { node.selfName() }
    Column(modifier.fillMaxSize().background(colors.panel)) {
        Header("Settings", back = { go.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(squircle(28.dp)).background(colors.bar)
                    .clickable { go.settings("profile") }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SelfAvatar(node, 88.dp)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground, maxLines = 2)
                    Spacer(Modifier.height(2.dp))
                    Text("Your profile", fontSize = 14.sp, color = colors.muted)
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.muted)
            }
            Spacer(Modifier.height(12.dp))
            SettingsRow(Icons.Outlined.Palette, "Appearance", "Light, dark or follow this device") { go.settings("appearance") }
            SettingsRow(Icons.AutoMirrored.Outlined.Chat, "Chats", "Live typing, sending files, pairing and how chats look") { go.settings("chats") }
            SettingsRow(Icons.Outlined.NotificationsNone, "Notifications", "Alerts for new messages") { go.settings("notifications") }
            SettingsRow(Icons.Outlined.Feedback, "Send feedback", "Report a problem or suggest an idea") { go.settings("feedback") }
            SettingsRow(Icons.Outlined.Info, "About LANDrop", "Version, what's new and updates") { go.settings("about") }
            Spacer(Modifier.height(32.dp))
        }
    }
}
