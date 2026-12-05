package io.github.engineerdilnawaz.landrop.core

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** Something this phone copied, kept only here: the Clipboard tab's Copied list. Never sent unless shared. */
@Serializable data class Copied(val id: String, val text: String, val at: Long)

private const val KEY = "copied_history"
private const val MAX_COPIED = 200
private val listOf = ListSerializer(Copied.serializer())

/** What this phone copied, newest first. */
fun Store.copied(): List<Copied> = setting(KEY)?.let { runCatching { wire.decodeFromString(listOf, it) }.getOrNull() }.orEmpty()

private fun Store.setCopied(items: List<Copied>) = setSetting(KEY, wire.encodeToString(listOf, items.take(MAX_COPIED)))

/** Adds text to the top; copying the same words again just moves them up. */
fun Store.addCopied(text: String) {
    val now = copied()
    if (now.firstOrNull()?.text == text) return
    setCopied(listOf(Copied(UUID.randomUUID().toString(), text, System.currentTimeMillis())) + now.filter { it.text != text })
}

fun Store.removeCopied(id: String) = setCopied(copied().filter { it.id != id })

fun Store.clearCopied() = setCopied(emptyList())

/**
 * Notes what's on the clipboard now, if it's new. Android lets only the app on screen read the clipboard, so this
 * runs when LANDrop gains focus and while it's open. Only the description is read until something new was copied, so
 * Android's "pasted from your clipboard" notice doesn't show every time. Passwords (marked sensitive) and what
 * LANDrop itself put there from a paired device are left out.
 */
fun captureClipboard(context: Context, store: Store) {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return
    val description = manager.primaryClipDescription ?: return
    val stamp = description.timestamp.toString()
    if (store.setting("copied_seen") == stamp) return
    store.setSetting("copied_seen", stamp)
    if (description.label == INCOMING_LABEL) return
    if (Build.VERSION.SDK_INT >= 33 && description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true) return
    val text = manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
    if (!text.isNullOrEmpty()) store.addCopied(text)
}

/** The clipboard label LANDrop gives what a paired device shared. */
const val INCOMING_LABEL = "LANDrop"
