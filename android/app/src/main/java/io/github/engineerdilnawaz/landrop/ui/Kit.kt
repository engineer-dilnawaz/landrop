package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// The building blocks every screen shares, after apps/web/app/ui.tsx: flat, no borders, no shadows.

/** The one toast: a pill in inverted colours with a tick or "!" dot, like the laptop's. */
@Stable
class Toaster {
    class Toast(val text: String, val alert: Boolean, val action: String?, val onAction: (() -> Unit)?, val at: Long = System.nanoTime())
    var current by mutableStateOf<Toast?>(null)
        private set

    fun show(text: String, alert: Boolean = false, action: String? = null, onAction: (() -> Unit)? = null) {
        // The same words already showing don't start it over.
        if (current?.text == text) return
        current = Toast(text, alert, action, onAction)
    }

    fun dismiss() { current = null }
}

val LocalToaster = staticCompositionLocalOf { Toaster() }

@Composable
fun ToastHost(toaster: Toaster, modifier: Modifier = Modifier) {
    val toast = toaster.current
    LaunchedEffect(toast) {
        if (toast == null || toast.alert) return@LaunchedEffect
        delay((1000L + toast.text.length * 45L).coerceIn(1600L, 6000L))
        toaster.dismiss()
    }
    // The last toast stays drawn while it slides away.
    var shown by remember { mutableStateOf(toast) }
    if (toast != null) shown = toast
    // Like the laptop's: up from below the screen's edge with a small overshoot, then back down past it.
    val away = with(LocalDensity.current) { 96.dp.roundToPx() } + WindowInsets.navigationBars.getBottom(LocalDensity.current)
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            toast != null,
            enter = slideInVertically(spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)) { it + away },
            exit = slideOutVertically(tween(320, easing = CubicBezierEasing(0.55f, 0f, 1f, 0.45f))) { it + away },
        ) {
            val shown = shown ?: return@AnimatedVisibility
            Row(
                Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp).clip(Pill).background(colors.foreground)
                    .padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(if (shown.alert) colors.danger else colors.accentFill), contentAlignment = Alignment.Center) {
                    Icon(if (shown.alert) Ico.Danger else Ico.Tick, null, Modifier.size(15.dp), tint = Color.White)
                }
                Spacer(Modifier.width(10.dp))
                Text(shown.text, color = colors.panel, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false))
                if (shown.action != null) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        shown.action, color = colors.panel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { shown.onAction?.invoke(); toaster.dismiss() },
                    )
                }
                if (shown.alert) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Ico.Close, "Dismiss", Modifier.size(28.dp).clip(CircleShape).clickable { toaster.dismiss() }.padding(5.dp), tint = colors.panel)
                }
            }
        }
    }
}

/** A sheet from the bottom with a grab handle, for every menu, choice and confirm. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, title: String? = null, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.panel,
        tonalElevation = 0.dp,
        shape = Squircle(28.dp, 28.dp, 0.dp, 0.dp),
        scrimColor = if (colors.dark) Color.Black.copy(alpha = 0.6f) else Color(0xFF0B141A).copy(alpha = 0.5f),
        dragHandle = { BottomSheetDefaults.DragHandle(width = 36.dp, height = 4.dp, color = colors.divider) },
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            if (title != null) {
                Text(title, Modifier.padding(horizontal = 24.dp), fontSize = 20.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
                if (subtitle != null) Text(subtitle, Modifier.padding(horizontal = 24.dp, vertical = 6.dp), fontSize = 14.sp, color = colors.muted)
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

/** A row in a sheet: an icon and words, 15sp, padded 24/14. */
@Composable
fun SheetItem(text: String, icon: ImageVector? = null, danger: Boolean = false, enabled: Boolean = true, hint: String? = null, onClick: () -> Unit) {
    val ink = when { !enabled -> colors.muted; danger -> colors.danger; else -> colors.foreground }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(22.dp), tint = ink)
            Spacer(Modifier.width(16.dp))
        }
        Column {
            Text(text, fontSize = 15.sp, color = ink)
            if (hint != null) Text(hint, fontSize = 13.sp, color = colors.muted)
        }
    }
}

/** Cancel and a filled answer, at the foot of a confirm sheet. */
@Composable
fun SheetButtons(confirm: String, danger: Boolean = false, enabled: Boolean = true, cancel: String = "Cancel", onCancel: () -> Unit, onConfirm: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextAction(cancel, onClick = onCancel)
        FilledAction(confirm, danger = danger, enabled = enabled, onClick = onConfirm)
    }
}

/** The laptop's FILLED_BUTTON: accent fill, white words, radius 8. */
@Composable
fun FilledAction(text: String, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.alpha(if (enabled) 1f else 0.4f).clip(Squircle(12.dp)).background(if (danger) colors.danger else colors.accentFill)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (danger) colors.panel else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
}

/** The laptop's TEXT_BUTTON: chip-on ink words. */
@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, color: Color = colors.chipOnInk, onClick: () -> Unit) {
    Text(
        text, modifier.clip(Squircle(12.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium,
    )
}

/** A chip-on pill button, like Pair, Share or Message. */
@Composable
fun ChipAction(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        text,
        modifier.clip(Squircle(16.dp)).background(if (danger) colors.danger.copy(alpha = 0.1f) else colors.chipOn)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
        color = if (danger) colors.danger else colors.chipOnInk, fontSize = 13.sp, fontWeight = FontWeight.Medium,
    )
}

/** A filter chip: foreground fill when on, field when off. */
@Composable
fun FilterChip(text: String, selected: Boolean, count: Int? = null, onClick: () -> Unit) {
    Row(
        Modifier.height(32.dp).clip(Squircle(16.dp)).background(if (selected) colors.foreground else colors.field)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (selected) colors.panel else colors.muted)
        if (count != null && count > 0) {
            Spacer(Modifier.width(6.dp))
            CountBadge(count)
        }
    }
}

/** An unread count: accent fill, white, capped at 99+. */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.height(20.dp).widthIn(min = 20.dp).clip(Squircle(12.dp)).background(colors.accentFill).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(if (count > 99) "99+" else "$count", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
}

/** A search field: 40dp, field fill, search icon and a clear ✕. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(40.dp).clip(Squircle(16.dp)).background(colors.field).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ico.Search, null, Modifier.size(18.dp), tint = colors.muted)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = colors.muted, fontSize = 15.sp)
            BasicTextField(
                value, onChange, singleLine = true, cursorBrush = SolidColor(colors.accent),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.foreground, fontSize = 15.sp), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) IconButton(onClick = { onChange("") }, Modifier.size(32.dp)) { Icon(Ico.Close, "Clear", Modifier.size(18.dp), tint = colors.muted) }
    }
}

/** A page header: 64dp, the title and an optional subtitle, actions on the right. */
@Composable
fun Header(title: String, subtitle: String? = null, back: (() -> Unit)? = null, titleColor: Color = colors.foreground, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(colors.panel).statusBarsPadding().height(64.dp).padding(start = if (back == null) 16.dp else 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (back != null) IconButton(onClick = back) { Icon(Ico.Back, "Back", tint = colors.foreground) }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = titleColor, maxLines = 1)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = colors.muted, maxLines = 1)
        }
        actions()
    }
}

/** An empty list: a soft circle with an icon, a title, words and maybe a button. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(CircleShape).background(colors.chipOn), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(42.dp), tint = colors.chipOnInk)
        }
        Spacer(Modifier.height(20.dp))
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, fontSize = 14.sp, color = colors.muted, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            FilledAction(action, onClick = onAction)
        }
    }
}

/** On/off with a label and a hint underneath; the switch is flat, accent when on. */
@Composable
fun SwitchRow(title: String, hint: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = if (enabled) colors.foreground else colors.muted)
            if (hint != null) Text(hint, fontSize = 13.sp, color = colors.muted)
        }
        Spacer(Modifier.width(16.dp))
        Switch(
            checked, onChange, enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = colors.accent, checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
                uncheckedTrackColor = colors.muted.copy(alpha = 0.35f), uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

/** One choice of several: a filled disc, accent with a white dot when picked. */
@Composable
fun RadioRow(title: String, hint: String?, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(if (selected) colors.accentFill else colors.muted.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, fontSize = 16.sp, color = colors.foreground)
            if (hint != null) Text(hint, fontSize = 13.sp, color = colors.muted)
        }
    }
}

/** A round tick mark for picking: accent with a tick, or a faint empty disc. */
@Composable
fun PickMark(picked: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(24.dp).clip(CircleShape).background(if (picked) colors.accentFill else colors.muted.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
        if (picked) Icon(Ico.Tick, null, Modifier.size(16.dp), tint = Color.White)
    }
}

/** A card: field fill, radius 16, for grouping settings. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(Squircle(22.dp)).background(colors.bar), content = content)

/** A small circle with an icon, for row leads. */
@Composable
fun IconTile(icon: ImageVector, background: Color = colors.field, tint: Color = colors.foreground, size: Int = 40, content: @Composable BoxScope.() -> Unit = {}) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size((size * 0.5f).dp), tint = tint)
        content()
    }
}
