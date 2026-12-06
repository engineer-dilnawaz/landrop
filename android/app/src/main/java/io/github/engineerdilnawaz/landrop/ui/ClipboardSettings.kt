package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.AutoShare
import io.github.engineerdilnawaz.landrop.core.ClipboardSettings
import io.github.engineerdilnawaz.landrop.core.KEEP_DAYS
import io.github.engineerdilnawaz.landrop.core.KEEP_ITEMS
import io.github.engineerdilnawaz.landrop.core.MAX_WORDS
import io.github.engineerdilnawaz.landrop.core.MAX_WORD_LENGTH

/** Each "share automatically" choice in plain words, with an example, as on the laptops. */
private val rules: List<Triple<String, String, String>> = listOf(
    Triple("links", "Web links", "https://example.com"),
    Triple("emails", "Email addresses", "name@example.com"),
    Triple("phones", "Phone numbers", "+92 300 1234567"),
    Triple("colors", "Colour codes", "#3BB87F"),
)

private fun AutoShare.on(id: String) = when (id) { "links" -> links; "emails" -> emails; "phones" -> phones; else -> colors }
private fun AutoShare.flip(id: String) = when (id) {
    "links" -> copy(links = !links); "emails" -> copy(emails = !emails); "phones" -> copy(phones = !phones); else -> copy(colors = !colors)
}

/**
 * The Clipboard tab's settings, from the cog in its header: the laptops' own. Keep a history; how much to keep (by
 * days or by count); what to share automatically; and clearing it all. Sections fold, one open at a time. Changes
 * apply at once.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClipboardSettingsSheet(settings: ClipboardSettings, entries: Int, onChange: (ClipboardSettings) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf(false) }
    val share = settings.autoShare

    if (confirming) {
        Sheet(
            { confirming = false }, title = "Clear all ${"%,d".format(entries)} entries?",
            subtitle = "Everything copied on this phone is removed from the history. What you already shared stays shared. This can’t be undone.",
        ) {
            SheetButtons("Clear history", danger = true, onCancel = { confirming = false }) { confirming = false; onClear() }
        }
        return
    }

    Sheet(onDismiss, title = "Clipboard settings") {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SwitchRow("Keep a history", "Text and pictures copied here. Passwords are skipped.", settings.on) { onChange(settings.copy(on = it)) }

            Fold(
                "How much to keep",
                if (settings.keepBy == "days") "Last ${settings.keepDays} days" else "Last ${"%,d".format(settings.keepItems)} entries",
                open == "keep", { open = if (open == "keep") null else "keep" },
            ) {
                Segmented(listOf("days" to "By days", "count" to "By count"), settings.keepBy) { onChange(settings.copy(keepBy = it)) }
                Spacer(Modifier.height(8.dp))
                if (settings.keepBy == "days") {
                    Segmented(KEEP_DAYS.map { "$it" to "$it days" }, "${settings.keepDays}") { onChange(settings.copy(keepDays = it.toInt())) }
                } else {
                    Segmented(KEEP_ITEMS.map { "$it" to "%,d".format(it) }, "${settings.keepItems}") { onChange(settings.copy(keepItems = it.toInt())) }
                }
                Text(
                    if (settings.keepBy == "days") "Entries older than this are removed." else "Older entries drop off first.",
                    Modifier.padding(top = 6.dp), fontSize = 12.5.sp, color = colors.muted,
                )
            }

            val sharing = rules.filter { share.on(it.first) }.map { it.second } +
                listOfNotNull(share.words.size.takeIf { it > 0 }?.let { if (it == 1) "1 phrase" else "$it phrases" })
            Fold("Share automatically", sharing.joinToString(", ").ifEmpty { "Off" }, open == "share", { open = if (open == "share") null else "share" }) {
                Text("Goes to every paired device as soon as it’s copied. Only whole copies count, not text that mentions one.", fontSize = 13.sp, lineHeight = 18.sp, color = colors.muted)
                Spacer(Modifier.height(12.dp))
                // Two by two; a tick shows which are on.
                for (pair in rules.chunked(2)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((id, label, example) in pair) RuleCard(label, example, share.on(id), Modifier.weight(1f)) {
                            onChange(settings.copy(autoShare = share.flip(id)))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Text with these words", fontSize = 15.sp, color = colors.foreground)
                Text("Whole words, any case. “invoice” matches “Invoice #42”.", fontSize = 13.sp, color = colors.muted)
                Spacer(Modifier.height(8.dp))
                var word by remember { mutableStateOf("") }
                fun add() {
                    val w = word.trim().take(MAX_WORD_LENGTH)
                    if (w.isNotEmpty() && share.words.none { it.equals(w, ignoreCase = true) } && share.words.size < MAX_WORDS) {
                        onChange(settings.copy(autoShare = share.copy(words = share.words + w)))
                    }
                    word = ""
                }
                if (share.words.size < MAX_WORDS) SettingsField(
                    word, { word = it.take(MAX_WORD_LENGTH) }, "Add a word or phrase",
                    keyboard = KeyboardOptions(imeAction = ImeAction.Done), onDone = ::add, fill = colors.panel,
                )
                if (share.words.isNotEmpty()) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (w in share.words) Row(
                        Modifier.clip(Squircle(10.dp)).background(colors.chipOn)
                            .clickable(onClickLabel = "Remove $w") { onChange(settings.copy(autoShare = share.copy(words = share.words - w))) }
                            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(w, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.chipOnInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(4.dp))
                        Icon(Ico.Close, null, Modifier.size(14.dp), tint = colors.chipOnInk)
                    }
                }
            }

            Box(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp).fillMaxWidth().clip(Squircle(14.dp))
                    .background(colors.danger.copy(alpha = 0.1f)).clickable(enabled = entries > 0) { confirming = true }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Clear history", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.danger.copy(alpha = if (entries > 0) 1f else 0.4f))
            }
        }
    }
}

/** A section that folds: its title and a one-line summary of the current choice, the controls when open. */
@Composable
private fun Fold(title: String, summary: String, open: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "fold")
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clip(Squircle(18.dp)).background(colors.field)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
                Text(summary, fontSize = 13.sp, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Ico.ArrowDown, null, Modifier.size(18.dp).rotate(turn), tint = colors.muted)
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { content() }
        }
    }
}

/** One "share automatically" choice: chip-on when on, with a tick. */
@Composable
private fun RuleCard(label: String, example: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(Squircle(14.dp)).background(if (on) colors.chipOn else colors.panel).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.padding(top = 2.dp).size(16.dp).clip(Squircle(5.dp)).background(if (on) colors.accentFill else colors.field),
            contentAlignment = Alignment.Center,
        ) { if (on) Icon(Ico.Tick, null, Modifier.size(12.dp), tint = Color.White) }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (on) colors.chipOnInk else colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(example, fontSize = 12.sp, color = if (on) colors.chipOnInk else colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
