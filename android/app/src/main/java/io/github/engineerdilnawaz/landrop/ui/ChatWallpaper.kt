package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

/** The wall behind a chat's messages: the wall colour with a faint pattern, as picked in Settings → Chats → Appearance. */
@Composable
fun ChatWallpaper(id: String, modifier: Modifier = Modifier) {
    val wall = colors.wall
    val ink = colors.doodle.copy(alpha = 0.8f)
    Box(modifier.drawBehind {
        drawRect(wall)
        clipRect { pattern(id, ink) }
    })
}

private fun DrawScope.pattern(id: String, ink: Color) {
    when (id) {
        "dots" -> tile(22.dp.toPx(), 22.dp.toPx()) { x, y -> drawCircle(ink, 1.5.dp.toPx(), Offset(x + 11.dp.toPx(), y + 11.dp.toPx())) }
        "grid" -> {
            val step = 32.dp.toPx()
            val line = 1.dp.toPx()
            var x = 0f
            while (x < size.width) { drawRect(ink, Offset(x, 0f), Size(line, size.height)); x += step }
            var y = 0f
            while (y < size.height) { drawRect(ink, Offset(0f, y), Size(size.width, line)); y += step }
        }
        "lines" -> {
            val step = 14.dp.toPx()
            val stroke = 1.dp.toPx()
            var start = -size.height
            while (start < size.width) {
                drawLine(ink, Offset(start, size.height), Offset(start + size.height, 0f), stroke)
                start += step
            }
        }
        "waves" -> {
            val w = 40.dp.toPx()
            val h = 14.dp.toPx()
            val stroke = Stroke(1.2.dp.toPx())
            var y = h / 2
            while (y < size.height + h) {
                val path = Path().apply {
                    moveTo(-w, y)
                    var x = -w
                    while (x < size.width + w) {
                        quadraticTo(x + w / 4, y - h / 3, x + w / 2, y)
                        quadraticTo(x + 3 * w / 4, y + h / 3, x + w, y)
                        x += w
                    }
                }
                drawPath(path, ink, style = stroke)
                y += h
            }
        }
        "doodles" -> doodles(ink)
    }
}

/** Calls draw for the top-left corner of every tile that covers the area. */
private inline fun DrawScope.tile(w: Float, h: Float, draw: (Float, Float) -> Unit) {
    var y = 0f
    while (y < size.height) {
        var x = 0f
        while (x < size.width) { draw(x, y); x += w }
        y += h
    }
}

/** A loose scatter of small outlines (rings, crosses, squiggles, drops) on a 144dp tile, offset so it doesn't read as a grid. */
private fun DrawScope.doodles(ink: Color) {
    val t = 144.dp.toPx()
    val u = 1.dp.toPx()
    val stroke = Stroke(1.4f * u)
    tile(t, t) { x, y ->
        drawCircle(ink, 6 * u, Offset(x + 22 * u, y + 24 * u), style = stroke)
        // A plus.
        drawLine(ink, Offset(x + 92 * u, y + 14 * u), Offset(x + 92 * u, y + 28 * u), 1.4f * u)
        drawLine(ink, Offset(x + 85 * u, y + 21 * u), Offset(x + 99 * u, y + 21 * u), 1.4f * u)
        // A squiggle.
        drawPath(Path().apply {
            moveTo(x + 40 * u, y + 70 * u)
            quadraticTo(x + 47 * u, y + 62 * u, x + 54 * u, y + 70 * u)
            quadraticTo(x + 61 * u, y + 78 * u, x + 68 * u, y + 70 * u)
        }, ink, style = stroke)
        // A drop, LANDrop's mark.
        drawPath(Path().apply {
            moveTo(x + 118 * u, y + 56 * u)
            quadraticTo(x + 127 * u, y + 68 * u, x + 124 * u, y + 74 * u)
            quadraticTo(x + 118 * u, y + 82 * u, x + 112 * u, y + 74 * u)
            quadraticTo(x + 109 * u, y + 68 * u, x + 118 * u, y + 56 * u)
        }, ink, style = stroke)
        drawCircle(ink, 2 * u, Offset(x + 16 * u, y + 108 * u))
        drawCircle(ink, 2 * u, Offset(x + 132 * u, y + 122 * u))
        // A small square, turned.
        drawPath(Path().apply {
            moveTo(x + 80 * u, y + 104 * u); lineTo(x + 88 * u, y + 112 * u); lineTo(x + 80 * u, y + 120 * u); lineTo(x + 72 * u, y + 112 * u); close()
        }, ink, style = stroke)
        // A tiny wave of three dots.
        for (i in 0..2) drawCircle(ink, 1.6f * u, Offset(x + (34 + i * 7) * u, y + (128 - (i % 2) * 4) * u))
    }
}
