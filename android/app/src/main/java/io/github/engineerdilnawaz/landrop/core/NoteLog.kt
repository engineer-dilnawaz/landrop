package io.github.engineerdilnawaz.landrop.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Every kind of entry in Notifications. A request's entry changes kind as it's answered, so it stays for reference. */
enum class NoteKind {
    PairRequest, PairAsked, Paired, PairDeclined, PairRefused, PairEnded, Unpaired,
    HistoryRequest, HistorySent, HistoryRefused,
    HistoryAsked, HistoryAllowed, HistoryRestored, HistoryDeclined, HistoryEmpty,
    ClipCopied, ClipUnshared, Joined,
}

/** One entry. [id] is the request's id where there is one, so its entry is updated in place; [count] is messages. */
@Serializable
data class Note(val id: String, val kind: NoteKind, val deviceId: String, val name: String, val at: Long, val count: Int? = null)

/** What happened, kept across restarts for the Notifications list: newest first, the last [MAX] kept, as on the laptops. */
class NoteLog(private val store: Store) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _notes = MutableStateFlow(
        store.setting(KEY)?.let { runCatching { json.decodeFromString<List<Note>>(it) }.getOrNull() }.orEmpty(),
    )
    val notes: StateFlow<List<Note>> = _notes

    @Synchronized
    fun add(id: String, kind: NoteKind, deviceId: String, name: String, count: Int? = null) {
        _notes.value = (listOf(Note(id, kind, deviceId, name, System.currentTimeMillis(), count)) + _notes.value.filter { it.id != id }).take(MAX)
        store.setSetting(KEY, json.encodeToString(_notes.value))
    }

    private companion object {
        const val KEY = "notes"
        const val MAX = 100
    }
}
