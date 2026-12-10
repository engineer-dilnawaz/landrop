package io.github.engineerdilnawaz.landrop.core

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri

/** How a picture or a recording is drawn: its width over height, and how long it plays. */
data class Measured(val ratio: Float?, val seconds: Int?)

/** Reads a photo's size, or a video's or recording's size and length, without decoding it. */
fun measure(context: Context, uri: Uri, mime: String): Measured = runCatching {
    when {
        mime.startsWith("image/") -> context.contentResolver.openInputStream(uri)?.use { input ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(input, null, bounds)
            Measured(if (bounds.outWidth > 0 && bounds.outHeight > 0) bounds.outWidth.toFloat() / bounds.outHeight else null, null)
        }
        mime.startsWith("video/") || mime.startsWith("audio/") -> MediaMetadataRetriever().run {
            try {
                setDataSource(context, uri)
                val seconds = ((extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000).toInt()
                val w = extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull()
                val h = extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull()
                val turned = extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()?.let { it % 180 != 0 } == true
                Measured(if (w != null && h != null && w > 0 && h > 0) (if (turned) h / w else w / h) else null, seconds)
            } finally { release() }
        }
        else -> null
    }
}.getOrNull() ?: Measured(null, null)
