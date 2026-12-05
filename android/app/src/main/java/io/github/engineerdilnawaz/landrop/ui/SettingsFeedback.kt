package io.github.engineerdilnawaz.landrop.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.BuildConfig

private val parts = listOf("Joining or pairing", "Sending files", "Chat and messages", "Clipboard", "Installing or updating", "Something else")
private val problems = listOf("Won't connect", "Too slow", "Froze or crashed", "File didn't arrive", "Confusing", "Looks wrong")
private val often = listOf("Every time", "Sometimes", "Just once")

/** Send feedback: pick what fits, add words only if you want to. Nothing from chats or files goes with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackPage() {
    val toaster = LocalToaster.current
    var kind by remember { mutableStateOf("problem") }
    var part by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf(setOf<String>()) }
    var howOften by remember { mutableStateOf<String?>(null) }
    var words by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var details by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }

    if (sent) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(88.dp).clip(CircleShape).background(colors.chipOn), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Check, null, Modifier.size(42.dp), tint = colors.chipOnInk)
            }
            Spacer(Modifier.height(20.dp))
            Text("Thank you", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
            Spacer(Modifier.height(6.dp))
            Text("It reached the developer, who reads every one.", fontSize = 14.sp, color = colors.muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            FilledAction("Send another") {
                kind = "problem"; part = null; tags = emptySet(); howOften = null; words = ""; email = ""; sent = false
            }
        }
        return
    }

    Text(
        "Pick what fits, and add a few words only if you want to. Only your choices, your words and the device details below are sent. Never your chats or files.",
        Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 14.sp, color = colors.muted,
    )
    Segmented(listOf("problem" to "Problem", "idea" to "Idea", "other" to "Something else"), kind, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { kind = it }

    GroupLabel("Which part?")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(squircle(16.dp)).background(colors.field).clickable { picking = true }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(part ?: "Choose one", Modifier.weight(1f), fontSize = 15.sp, color = if (part == null) colors.muted else colors.foreground)
        Icon(Icons.Outlined.ExpandMore, null, tint = colors.muted)
    }

    if (kind == "problem") {
        GroupLabel("What happened?")
        FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in problems) FilterChip(t, t in tags) { tags = if (t in tags) tags - t else tags + t }
        }
        GroupLabel("How often?")
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (o in often) FilterChip(o, howOften == o) { howOften = if (howOften == o) null else o }
        }
    }

    GroupLabel("Anything else? (optional)")
    SettingsField(
        words, { words = it },
        when (kind) { "problem" -> "What were you trying to do?"; "idea" -> "What would make LANDrop better for you?"; else -> "Anything you like" },
        Modifier.padding(horizontal = 16.dp), max = 2000, singleLine = false, minHeight = 112.dp,
    )
    GroupLabel("Email (optional, only if you want a reply)")
    SettingsField(email, { email = it.trim() }, "you@example.com", Modifier.padding(horizontal = 16.dp), keyboard = KeyboardOptions(keyboardType = KeyboardType.Email))

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp).clip(squircle(16.dp)).background(colors.bar)) {
        Row(Modifier.fillMaxWidth().clickable { details = !details }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.PhoneAndroid, null, Modifier.size(20.dp), tint = colors.muted)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Your device details will be sent too", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
                Text("So the problem can be reproduced. No name, no network and no address.", fontSize = 12.sp, color = colors.muted)
            }
            Icon(if (details) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = colors.muted)
        }
        AnimatedVisibility(details) {
            Text(
                "LANDrop ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n${Build.MANUFACTURER} ${Build.MODEL}\nAndroid ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                Modifier.padding(start = 44.dp, end = 14.dp, bottom = 14.dp), fontSize = 13.sp, color = colors.muted,
            )
        }
    }

    val ready = words.trim().length >= 3 || (kind == "problem" && tags.isNotEmpty())
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
        FilledAction("Send", enabled = ready) {
            toaster.show("Sending feedback is coming soon")
            sent = true
        }
    }

    if (picking) {
        Sheet(onDismiss = { picking = false }, title = "Which part?") {
            for (p in parts) {
                Row(Modifier.fillMaxWidth().clickable { part = p; picking = false }.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p, Modifier.weight(1f), fontSize = 15.sp, color = colors.foreground)
                    if (p == part) Icon(Icons.Outlined.Check, null, tint = colors.accent)
                }
            }
        }
    }
}

