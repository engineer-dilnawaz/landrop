package io.github.engineerdilnawaz.landrop.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.BuildConfig
import io.github.engineerdilnawaz.landrop.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.engineerdilnawaz.landrop.core.Node
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One settings page, by its name in the route. */
@Composable
fun SettingsPage(node: Node, page: String, go: Go) {
    val title = when (page) {
        "profile" -> "Profile"
        "appearance" -> "Appearance"
        "chats" -> "Chats"
        "notifications" -> "Notifications"
        "feedback" -> "Send feedback"
        "about" -> "About LANDrop"
        else -> "Settings"
    }
    Column(Modifier.fillMaxSize().background(colors.panel)) {
        Header(title, back = { go.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()) {
            when (page) {
                "profile" -> ProfilePage(node)
                "appearance" -> AppearancePage(node)
                "chats" -> ChatsSettingsPage(node)
                "notifications" -> NotificationsPage(node)
                "feedback" -> FeedbackPage()
                "about" -> AboutPage(node)
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** A setting saved as "on"/"off", with its default. */
@Composable
fun switchSetting(node: Node, key: String, default: Boolean): Boolean =
    query(node, default, key) { node.store.switch(key, default) }

fun Node.setSwitch(key: String, on: Boolean) = store.setSetting(key, if (on) "on" else "off")

/** The settings write off the main thread: the database never holds up a tap. */
fun Node.save(write: Node.() -> Unit) { scope.launch { write() } }

// ---------- Profile ----------

@Composable
private fun ColumnScope.ProfilePage(node: Node) {
    val toaster = LocalToaster.current
    val name = query(node, null as String?) { node.selfName() }
    val chosen = query(node, null as String?) { node.store.setting("avatar") }
    var all by remember { mutableStateOf(false) }
    val own by node.avatars.self.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // The system's photo picker: it hands over just the one picture, so no storage permission is asked for.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { if (!node.usePhoto(uri)) toaster.show("That picture couldn't be opened") }
    }
    val pickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp)) {
        SelfAvatar(node, 112.dp)
        Box(
            Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(44.dp).clip(CircleShape).background(colors.panel).padding(3.dp)
                .clip(CircleShape).background(colors.accentFill).clickable { pickPhoto() },
            contentAlignment = Alignment.Center,
        ) { Icon(Ico.Camera, "Change picture", Modifier.size(20.dp), tint = Color.White) }
    }
    Text(
        "Everyone on this Wi-Fi sees this next to your name.",
        Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 14.dp), fontSize = 13.sp, color = colors.muted, textAlign = TextAlign.Center,
    )

    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Pick an avatar", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
        TextAction("See all ${avatarChoices.size}") { all = true }
    }
    // Six to pick from at a glance; the chosen one takes the last place when it isn't among the first six.
    val quick = avatarChoices.take(6).let { first ->
        if (chosen == null || first.any { it.first == chosen }) first else first.dropLast(1) + avatarChoices.first { it.first == chosen }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for ((id, res) in quick) AvatarChoice(res, id, id == chosen, 48) { node.pickAvatar(id) }
    }

    Card(Modifier.padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().clickable { pickPhoto() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(squircle(12.dp)).background(colors.panel), contentAlignment = Alignment.Center) {
                Icon(Ico.Gallery, null, Modifier.size(22.dp), tint = colors.foreground)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (own != null) "Change your photo" else "Use your own photo", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
                Text("JPEG or PNG. It's cropped to a square.", fontSize = 13.sp, color = colors.muted)
            }
            Icon(Ico.ArrowRight, null, tint = colors.muted)
        }
        if (own != null) {
            Row(Modifier.fillMaxWidth().clickable { node.removePhoto() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(squircle(12.dp)).background(colors.panel), contentAlignment = Alignment.Center) {
                    Icon(Ico.Trash, null, Modifier.size(22.dp), tint = colors.danger)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Remove photo", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.danger)
                    Text("Back to the face this phone started with.", fontSize = 13.sp, color = colors.muted)
                }
            }
        }
    }

    if (name != null) {
        var draft by remember(name) { mutableStateOf(name) }
        var saved by remember { mutableStateOf(false) }
        LaunchedEffect(saved) { if (saved) { delay(2200); saved = false } }
        Card(Modifier.padding(top = 6.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Display name", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
                Text("Shown next to your messages and in the device list.", fontSize = 13.sp, color = colors.muted)
                Spacer(Modifier.height(12.dp))
                SettingsField(draft, { draft = it }, "Your name", icon = Ico.User, max = 64)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (saved) {
                        Icon(Ico.Tick, null, Modifier.size(18.dp), tint = colors.accent)
                        Spacer(Modifier.width(4.dp))
                        Text("Saved", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.accent)
                        Spacer(Modifier.width(12.dp))
                    }
                    FilledAction("Save name", enabled = draft.isNotBlank() && draft.trim() != name) {
                        node.rename(draft)
                        saved = true
                    }
                }
            }
        }
    }

    if (all) {
        Sheet(onDismiss = { all = false }, title = "Pick an avatar") {
            Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
                for (row in avatarChoices.chunked(4)) {
                    Row(Modifier.fillMaxWidth()) {
                        for ((id, res) in row) {
                            Column(
                                Modifier.weight(1f).clip(squircle(16.dp)).clickable { node.pickAvatar(id); all = false }.padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AvatarChoice(res, id, id == chosen, 64, null)
                                Spacer(Modifier.height(6.dp))
                                Text(id.replaceFirstChar { it.uppercase() }, fontSize = 12.sp, color = if (id == chosen) colors.accent else colors.muted)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** An animal to pick: ringed in the accent, with a gap of panel colour, when it's the one. */
@Composable
private fun AvatarChoice(res: Int, label: String, picked: Boolean, size: Int, onClick: (() -> Unit)?) {
    Box(
        Modifier.size((size + 8).dp).clip(CircleShape).background(if (picked) colors.accent else Color.Transparent)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(2.5.dp).clip(CircleShape).background(colors.panel).padding(1.5.dp),
        contentAlignment = Alignment.Center,
    ) { Image(painterResource(res), label, Modifier.fillMaxSize().clip(CircleShape)) }
}

// ---------- Notifications ----------

@Composable
private fun NotificationsPage(node: Node) {
    val context = LocalContext.current
    val notify = switchSetting(node, "notify", true)
    val text = switchSetting(node, "notify_text", true)
    Card(Modifier.padding(top = 8.dp)) {
        SwitchRow("Notify me about new messages", "A banner and a sound when a message arrives and the chat isn't open.", notify) { on -> node.save { setSwitch("notify", on) } }
        SwitchRow("Show message text", "Off hides the message, so a banner only says who wrote.", text && notify, enabled = notify) { on -> node.save { setSwitch("notify_text", on) } }
    }
    Card(Modifier.padding(top = 6.dp)) {
        SettingsRow(Ico.Sliders, "System notification settings", "Sounds, vibration and what shows on the lock screen") {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }
}

// ---------- About ----------

@Composable
private fun AboutPage(node: Node) {
    val toaster = LocalToaster.current
    Card(Modifier.padding(top = 8.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(squircle(16.dp)).background(colors.accentFill), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize().aspectRatio(1f))
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text("LANDrop", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                Text("Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}", fontSize = 13.sp, color = colors.muted)
            }
        }
        SettingsRow(Ico.Magic, "What's new in this version", "See what changed in ${BuildConfig.VERSION_NAME}") {
            toaster.show("What's new is coming soon")
        }
    }
    GroupLabel("Updates")
    Card {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.Refresh, null, Modifier.size(22.dp), tint = colors.muted)
            Spacer(Modifier.width(14.dp))
            Text("Updates come from the Play Store.", fontSize = 14.sp, color = colors.foreground)
        }
    }
    GroupLabel("This phone")
    Card {
        Column(Modifier.padding(16.dp)) {
            Text("Device id", fontSize = 13.sp, color = colors.muted)
            Text(node.store.identity.id.take(12), fontSize = 15.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, color = colors.foreground)
        }
    }
}
