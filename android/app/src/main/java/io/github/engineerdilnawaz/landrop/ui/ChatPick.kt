package io.github.engineerdilnawaz.landrop.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.github.engineerdilnawaz.landrop.core.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Something picked to send, read once when it's picked: its name, size and type, and for pictures their shape, for
 * videos and audio their length, for a folder how many files it holds.
 */
data class Picked(
    val uri: String,
    val name: String,
    val size: Long,
    val mime: String,
    val ratio: Float = 4f / 3f,
    val seconds: Int = 0,
    val folderFiles: Int? = null,
) {
    val image get() = mime.startsWith("image/")
    val video get() = mime.startsWith("video/")
    val audio get() = mime.startsWith("audio/")
    val picture get() = image || video
}

/** The ways to pick: the gallery, the camera (photo or video), the file manager, a folder. */
class Pickers(
    val gallery: () -> Unit,
    val photo: () -> Unit,
    val video: () -> Unit,
    val files: () -> Unit,
    val folder: () -> Unit,
    /** Something already on this phone (a copied image): described and added like a pick. */
    val adopt: (Uri) -> Unit,
)

/** The system's own pickers, wired to hand back what was chosen, already described. */
@Composable
fun rememberPickers(onPicked: (List<Picked>) -> Unit, onFail: (String) -> Unit): Pickers {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun describe(uris: List<Uri>, folder: Boolean = false, pasted: Boolean = false) {
        if (uris.isEmpty()) return
        scope.launch {
            val picked = withContext(Dispatchers.IO) { uris.mapNotNull { if (folder) describeFolder(context, it) else describeFile(context, it) } }
                // A paste comes with whatever name the other app gave its copy (often a long number): name it plainly.
                .map { p -> if (!pasted) p else p.copy(name = (if (p.mime == "image/gif") "Pasted GIF" else "Pasted image") + p.name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }) }
            if (picked.isEmpty()) onFail("Couldn't read that") else onPicked(picked)
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { describe(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { describe(it) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let { u -> describe(listOf(u), folder = true) } }
    // The camera saves into this app's cache, through its file provider; the result says whether it did.
    val shot = remember { arrayOfNulls<Uri>(1) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> shot[0]?.takeIf { ok }?.let { describe(listOf(it)) } }
    val takeVideo = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok -> shot[0]?.takeIf { ok }?.let { describe(listOf(it)) } }
    fun cameraUri(ext: String): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val name = (if (ext == "mp4") "VID_" else "IMG_") + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date()) + ".$ext"
        return FileProvider.getUriForFile(context, "${context.packageName}.files", File(dir, name)).also { shot[0] = it }
    }
    // The camera needs this app's camera permission, since the app declares it (for scanning codes).
    val pending = remember { arrayOfNulls<() -> Unit>(1) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending[0]?.invoke() else onFail("Allow the camera in Settings to take photos here")
        pending[0] = null
    }
    fun withCamera(go: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) go()
        else { pending[0] = go; permission.launch(Manifest.permission.CAMERA) }
    }
    return remember {
        Pickers(
            gallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            photo = { withCamera { takePhoto.launch(cameraUri("jpg")) } },
            video = { withCamera { takeVideo.launch(cameraUri("mp4")) } },
            files = { files.launch(arrayOf("*/*")) },
            folder = { folder.launch(null) },
            adopt = { describe(listOf(it), pasted = true) },
        )
    }
}

private fun describeFile(context: Context, uri: Uri): Picked? = runCatching {
    val resolver = context.contentResolver
    var name = uri.lastPathSegment ?: "File"
    var size = 0L
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            c.getString(0)?.let { name = it }
            if (!c.isNull(1)) size = c.getLong(1)
        }
    }
    val mime = resolver.getType(uri) ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
    val measured = io.github.engineerdilnawaz.landrop.core.measure(context, uri, mime)
    Picked(uri.toString(), name, size, mime, measured.ratio ?: 4f / 3f, measured.seconds ?: 0)
}.getOrNull()

/** A folder: its name, and how many files it holds and how big they are, counted through it (up to 10,000). */
private fun describeFolder(context: Context, tree: Uri): Picked? = runCatching {
    val resolver = context.contentResolver
    val root = DocumentsContract.getTreeDocumentId(tree)
    var name = root.substringAfterLast(':').substringAfterLast('/').ifEmpty { "Folder" }
    resolver.query(DocumentsContract.buildDocumentUriUsingTree(tree, root), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0)?.let { n -> name = n } }
    var files = 0
    var size = 0L
    val queue = ArrayDeque(listOf(root))
    while (queue.isNotEmpty() && files < 10_000) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, queue.removeFirst())
        resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == DocumentsContract.Document.MIME_TYPE_DIR) queue.add(c.getString(0))
                else { files++; if (!c.isNull(2)) size += c.getLong(2) }
            }
        }
    }
    Picked(tree.toString(), name, size, DocumentsContract.Document.MIME_TYPE_DIR, folderFiles = files)
}.getOrNull()

/**
 * What's picked, inside the composer above the words, as the laptop's tray: how many and how big, Clear all, and one small card each that
 * scrolls sideways, each with its own ✕.
 */
@Composable
fun PickedTray(items: List<Picked>, onRemove: (Int) -> Unit, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${items.size} ${if (items.size == 1) "item" else "items"} · ${bytes(items.sumOf { it.size })}",
                Modifier.weight(1f), fontSize = 13.sp, color = colors.muted,
            )
            if (items.size > 1) Text(
                "Clear all", Modifier.clip(Pill).clickable(onClick = onClear).padding(horizontal = 8.dp, vertical = 4.dp),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.chipOnInk,
            )
        }
        Spacer(Modifier.size(8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(items, key = { i, p -> "${p.uri}#$i" }) { i, p -> PickedCard(p) { onRemove(i) } }
        }
    }
}

@Composable
private fun PickedCard(p: Picked, onRemove: () -> Unit) {
    Column(Modifier.width(76.dp)) {
        Box(Modifier.size(76.dp).clip(Squircle(14.dp)).background(if (colors.dark) colors.panel else colors.field)) {
            when {
                p.picture -> {
                    rememberThumbnail(p.uri, 256)?.let {
                        androidx.compose.foundation.Image(it, null, Modifier.size(76.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    }
                    if (p.video) Badge(clock(p.seconds), Modifier.align(Alignment.BottomStart).padding(4.dp))
                }
                p.folderFiles != null -> Box(Modifier.align(Alignment.Center).size(40.dp).clip(Squircle(11.dp)).background(Color(0xFFF59E0B)), contentAlignment = Alignment.Center) {
                    Icon(Ico.Folder, null, Modifier.size(20.dp), tint = Color.White)
                }
                else -> {
                    val ext = p.name.substringAfterLast('.', "").uppercase().take(4).ifEmpty { "FILE" }
                    Box(Modifier.align(Alignment.Center).size(40.dp).clip(Squircle(11.dp)).background(extColour(ext)), contentAlignment = Alignment.Center) {
                        if (p.audio) Icon(Ico.Sound, null, Modifier.size(20.dp), tint = Color.White)
                        else Text(ext, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) { Icon(Ico.Close, "Remove ${p.name}", Modifier.size(13.dp), tint = Color.White) }
        }
        Spacer(Modifier.size(4.dp))
        Text(
            p.name,
            fontSize = 11.5.sp, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Opens something on this phone in the app that handles its kind, or says nothing can. */
fun openOutside(context: Context, uri: String, mime: String?, onFail: (String) -> Unit) {
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
        .setDataAndType(Uri.parse(uri), mime ?: context.contentResolver.getType(Uri.parse(uri)) ?: "*/*")
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    try { context.startActivity(intent) } catch (_: android.content.ActivityNotFoundException) { onFail("No app on this phone opens that") }
}

