package io.github.engineerdilnawaz.landrop.core

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.engineerdilnawaz.landrop.crypto.PairCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString

/** A device this phone is paired with. */
data class PairedDevice(
    val id: String,
    val name: String,
    val publicKey: String,
    /** Where it answered last; null until it's been heard. */
    val url: String?,
    val lastSeen: Long?,
    val unpaired: Boolean,
    val face: String?,
    /** When it was paired: where a chat with nothing said yet sits in the list. */
    val pairedAt: Long,
)

/** A message in a paired chat. This phone's own are stored as sent by "self". */
data class Message(
    val id: String,
    val chatId: String,
    val senderId: String,
    val senderName: String,
    val createdAt: Long,
    val text: String?,
    val replyTo: ReplyTo?,
    /** This phone's own: the other device has it (it left the outbox). */
    val delivered: Boolean,
)

data class Clip(val id: String, val text: String, val at: Long, val deviceId: String)

/**
 * Everything this phone keeps, in one SQLite database: its identity, its name and settings, paired devices and their
 * chats, the outbox of news still to deliver, and what's been read. The phone's own counterpart of a laptop's
 * contacts.db. Every change bumps `changes`, which the screens watch to read again.
 */
class Store(context: Context) : SQLiteOpenHelper(context, "landrop.db", null, 1) {
    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes
    private fun changed() = _changes.value++

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE kv (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        db.execSQL(
            """CREATE TABLE devices (id TEXT PRIMARY KEY, name TEXT NOT NULL, public_key TEXT NOT NULL, url TEXT,
               last_seen INTEGER, unpaired INTEGER NOT NULL DEFAULT 0, face TEXT, paired_at INTEGER NOT NULL)""",
        )
        db.execSQL(
            """CREATE TABLE messages (id TEXT PRIMARY KEY, chat_id TEXT NOT NULL, sender_id TEXT NOT NULL, sender_name TEXT NOT NULL,
               created_at INTEGER NOT NULL, text TEXT, reply_to TEXT, delivered INTEGER NOT NULL DEFAULT 0, vouch TEXT)""",
        )
        db.execSQL("CREATE INDEX messages_chat ON messages (chat_id, created_at)")
        db.execSQL("CREATE TABLE outbox (seq INTEGER PRIMARY KEY AUTOINCREMENT, device_id TEXT NOT NULL, event TEXT NOT NULL, message_id TEXT)")
        db.execSQL("CREATE TABLE reads (chat_id TEXT NOT NULL, device_id TEXT NOT NULL, up_to INTEGER NOT NULL, PRIMARY KEY (chat_id, device_id))")
        db.execSQL("CREATE TABLE nonces (nonce TEXT PRIMARY KEY, at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE clips (id TEXT PRIMARY KEY, text TEXT NOT NULL, at INTEGER NOT NULL, device_id TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    // ---------- Identity and settings ----------

    private fun get(key: String): String? =
        readableDatabase.rawQuery("SELECT value FROM kv WHERE key = ?", arrayOf(key)).use { if (it.moveToFirst()) it.getString(0) else null }

    private fun put(key: String, value: String) {
        writableDatabase.insertWithOnConflict("kv", null, ContentValues().apply { put("key", key); put("value", value) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** This phone's long-term identity, made on first start. It never leaves the phone except its public half. */
    val identity: PairCrypto.Identity by lazy {
        val private = get("private_key")
        val public = get("public_key")
        if (private != null && public != null) PairCrypto.Identity(PairCrypto.unb64(private), public)
        else PairCrypto.newIdentity().also {
            put("private_key", PairCrypto.b64(it.privateKeyBytes))
            put("public_key", it.publicKey)
        }
    }

    /** A setting from the Settings tab: theme, accent, wallpaper and the like. */
    fun setting(key: String): String? = get("setting.$key")
    fun setSetting(key: String, value: String) = put("setting.$key", value).also { changed() }
    fun clearSetting(key: String) = writableDatabase.delete("kv", "key = ?", arrayOf("setting.$key")).also { changed() }
    /** An on/off setting ("on" or "off"), or `default` if it was never set. */
    fun switch(key: String, default: Boolean): Boolean = setting(key)?.let { it == "on" } ?: default

    fun name(): String? = get("name")
    fun setName(name: String) = put("name", name).also { changed() }

    /** How Pair confirms: typing the code shown on the other device (the default, as on laptops), or comparing codes. */
    fun pairMode(): String = if (get("pair_mode") == "compare") "compare" else "type"
    fun setPairMode(mode: String) = put("pair_mode", mode).also { changed() }

    // ---------- Paired devices ----------

    private fun Cursor.device() = PairedDevice(
        id = getString(0), name = getString(1), publicKey = getString(2), url = getString(3),
        lastSeen = if (isNull(4)) null else getLong(4), unpaired = getInt(5) == 1, face = getString(6), pairedAt = getLong(7),
    )

    private val deviceColumns = "id, name, public_key, url, last_seen, unpaired, face, paired_at"

    fun paired(): List<PairedDevice> =
        readableDatabase.rawQuery("SELECT $deviceColumns FROM devices ORDER BY paired_at", null).use { c -> buildList { while (c.moveToNext()) add(c.device()) } }

    fun byId(id: String): PairedDevice? =
        readableDatabase.rawQuery("SELECT $deviceColumns FROM devices WHERE id = ?", arrayOf(id)).use { if (it.moveToFirst()) it.device() else null }

    /** Keeps a device both people confirmed; pairing again with the same device carries on the same chat. */
    fun add(id: String, name: String, publicKey: String, url: String) {
        writableDatabase.insertWithOnConflict(
            "devices", null,
            ContentValues().apply {
                put("id", id); put("name", name); put("public_key", publicKey); put("url", url)
                put("last_seen", System.currentTimeMillis()); put("unpaired", 0); put("paired_at", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        changed()
    }

    /** It was heard at `url` (Bonjour, or a request from it). */
    fun seen(id: String, url: String, face: String? = null) {
        val values = ContentValues().apply { put("url", url); put("last_seen", System.currentTimeMillis()); face?.let { put("face", it) } }
        if (writableDatabase.update("devices", values, "id = ?", arrayOf(id)) > 0) changed()
    }

    fun rename(id: String, name: String) {
        if (writableDatabase.update("devices", ContentValues().apply { put("name", name) }, "id = ? AND name != ?", arrayOf(id, name)) > 0) changed()
    }

    /** Unpaired: history stays readable, nothing more is sent, and what was waiting is dropped. */
    fun unpair(id: String) {
        writableDatabase.update("devices", ContentValues().apply { put("unpaired", 1) }, "id = ?", arrayOf(id))
        writableDatabase.delete("outbox", "device_id = ?", arrayOf(id))
        changed()
    }

    // ---------- Messages ----------

    private fun Cursor.message() = Message(
        id = getString(0), chatId = getString(1), senderId = getString(2), senderName = getString(3), createdAt = getLong(4),
        text = getString(5), replyTo = getString(6)?.let { wire.decodeFromString<ReplyTo>(it) }, delivered = getInt(7) == 1,
    )

    private val messageColumns = "id, chat_id, sender_id, sender_name, created_at, text, reply_to, delivered"

    fun messages(chatId: String): List<Message> =
        readableDatabase.rawQuery("SELECT $messageColumns FROM messages WHERE chat_id = ? ORDER BY created_at, rowid", arrayOf(chatId))
            .use { c -> buildList { while (c.moveToNext()) add(c.message()) } }

    /** The newest `limit` messages of a chat, oldest first: a chat opens on a page of these, not on all of them. */
    fun newestMessages(chatId: String, limit: Int): List<Message> =
        readableDatabase.rawQuery(
            "SELECT $messageColumns FROM messages WHERE chat_id = ? ORDER BY created_at DESC, rowid DESC LIMIT ?", arrayOf(chatId, "$limit"),
        ).use { c -> buildList { while (c.moveToNext()) add(c.message()) }.asReversed() }

    /** Ids and times of a chat's messages whose words contain `q` (any case), newest first, for search in a chat. */
    fun chatMatches(chatId: String, q: String, limit: Int = 500): List<Pair<String, Long>> {
        val like = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        return readableDatabase.rawQuery(
            "SELECT id, created_at FROM messages WHERE chat_id = ? AND text LIKE ? ESCAPE '\\' ORDER BY created_at DESC, rowid DESC LIMIT ?",
            arrayOf(chatId, like, "$limit"),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getLong(1)) } }
    }

    /** How many of a chat's messages are at `at` or newer: the page size that reaches back to a message from then. */
    fun countSince(chatId: String, at: Long): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM messages WHERE chat_id = ? AND created_at >= ?", arrayOf(chatId, "$at"))
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun message(id: String): Message? =
        readableDatabase.rawQuery("SELECT $messageColumns FROM messages WHERE id = ?", arrayOf(id)).use { if (it.moveToFirst()) it.message() else null }

    /** The last message of each chat, for the chat list. */
    fun lastMessages(): Map<String, Message> =
        readableDatabase.rawQuery(
            "SELECT $messageColumns FROM messages m WHERE rowid = (SELECT rowid FROM messages WHERE chat_id = m.chat_id ORDER BY created_at DESC, rowid DESC LIMIT 1)",
            null,
        ).use { c -> buildMap { while (c.moveToNext()) c.message().let { put(it.chatId, it) } } }

    /** For search: each chat's newest message whose words contain `q` (any case). */
    fun newestMatches(q: String): Map<String, Message> {
        val like = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        return readableDatabase.rawQuery(
            "SELECT $messageColumns FROM messages WHERE text LIKE ? ESCAPE '\\' ORDER BY created_at, rowid", arrayOf(like),
        ).use { c -> buildMap { while (c.moveToNext()) c.message().let { put(it.chatId, it) } } }
    }

    /** Adds a message unless one with its id is already here; true when it's new. */
    fun addMessage(m: Message, vouch: String? = null): Boolean {
        val values = ContentValues().apply {
            put("id", m.id); put("chat_id", m.chatId); put("sender_id", m.senderId); put("sender_name", m.senderName)
            put("created_at", m.createdAt); put("text", m.text); put("reply_to", m.replyTo?.let { wire.encodeToString(it) })
            put("delivered", if (m.delivered) 1 else 0); put("vouch", vouch)
        }
        val added = writableDatabase.insertWithOnConflict("messages", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
        if (added) changed()
        return added
    }

    /** The other side's word that they sent each of their messages in a chat, by message id: given back with a history. */
    fun vouches(chatId: String): Map<String, String> =
        readableDatabase.rawQuery("SELECT id, vouch FROM messages WHERE chat_id = ? AND vouch IS NOT NULL", arrayOf(chatId))
            .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) } }

    fun deleteMessage(id: String) {
        writableDatabase.delete("messages", "id = ?", arrayOf(id))
        changed()
    }

    /** Removes this chat's messages from this phone only; the other side keeps its copy. */
    fun clearChat(chatId: String) {
        writableDatabase.delete("messages", "chat_id = ?", arrayOf(chatId))
        changed()
    }

    /** A setting holding a list, such as pinned chats or pinned messages. */
    fun list(key: String): List<String> = setting(key)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
    fun setList(key: String, values: List<String>) = setSetting(key, values.joinToString("\n"))

    // ---------- Reads ----------

    fun markRead(chatId: String, deviceId: String, upTo: Long) {
        // Android 10's SQLite predates upsert.
        writableDatabase.execSQL("INSERT OR IGNORE INTO reads (chat_id, device_id, up_to) VALUES (?, ?, 0)", arrayOf(chatId, deviceId))
        writableDatabase.execSQL("UPDATE reads SET up_to = max(up_to, ?) WHERE chat_id = ? AND device_id = ?", arrayOf<Any>(upTo, chatId, deviceId))
        changed()
    }

    fun readUpTo(chatId: String, deviceId: String): Long =
        readableDatabase.rawQuery("SELECT up_to FROM reads WHERE chat_id = ? AND device_id = ?", arrayOf(chatId, deviceId)).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    /** Messages from the other device newer than what this phone read. */
    fun unread(chatId: String): Int =
        readableDatabase.rawQuery(
            "SELECT count(*) FROM messages WHERE chat_id = ? AND sender_id != 'self' AND created_at > ?",
            arrayOf(chatId, readUpTo(chatId, "self").toString()),
        ).use { it.moveToFirst(); it.getInt(0) }

    // ---------- Outbox ----------

    data class Outgoing(val seq: Long, val event: PeerEvent, val messageId: String?)

    fun enqueue(deviceId: String, event: PeerEvent, messageId: String? = null) {
        writableDatabase.insert("outbox", null, ContentValues().apply {
            put("device_id", deviceId); put("event", wire.encodeToString<PeerEvent>(event)); put("message_id", messageId)
        })
    }

    fun next(deviceId: String): Outgoing? =
        readableDatabase.rawQuery("SELECT seq, event, message_id FROM outbox WHERE device_id = ? ORDER BY seq LIMIT 1", arrayOf(deviceId))
            .use { if (it.moveToFirst()) Outgoing(it.getLong(0), wire.decodeFromString(it.getString(1)), it.getString(2)) else null }

    /** It was heard: off the outbox, and its message shows as delivered. */
    fun done(item: Outgoing) {
        writableDatabase.delete("outbox", "seq = ?", arrayOf(item.seq.toString()))
        if (item.messageId != null) {
            writableDatabase.update("messages", ContentValues().apply { put("delivered", 1) }, "id = ?", arrayOf(item.messageId))
            changed()
        }
    }

    fun withNews(): List<String> =
        readableDatabase.rawQuery("SELECT DISTINCT device_id FROM outbox", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    // ---------- Replays ----------

    /** True the first time a signed request's one-time value is seen; old ones are forgotten once they'd be refused anyway. */
    fun rememberNonce(nonce: String, at: Long, maxAgeMs: Long): Boolean {
        writableDatabase.delete("nonces", "at < ?", arrayOf((System.currentTimeMillis() - 2 * maxAgeMs).toString()))
        return writableDatabase.insertWithOnConflict("nonces", null, ContentValues().apply { put("nonce", nonce); put("at", at) }, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    // ---------- Clipboard ----------

    fun addClip(clip: Clip): Boolean {
        val values = ContentValues().apply { put("id", clip.id); put("text", clip.text); put("at", clip.at); put("device_id", clip.deviceId) }
        return (writableDatabase.insertWithOnConflict("clips", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L).also { if (it) changed() }
    }

    /** Every shared clip, newest first. */
    fun clips(): List<Clip> =
        readableDatabase.rawQuery("SELECT id, text, at, device_id FROM clips ORDER BY at DESC", null)
            .use { c -> buildList { while (c.moveToNext()) add(Clip(c.getString(0), c.getString(1), c.getLong(2), c.getString(3))) } }

    fun removeClip(id: String, deviceId: String) {
        if (writableDatabase.delete("clips", "id = ? AND device_id = ?", arrayOf(id, deviceId)) > 0) changed()
    }
}
