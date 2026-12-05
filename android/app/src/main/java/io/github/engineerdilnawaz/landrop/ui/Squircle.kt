package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Figma's smooth corners ("corner smoothing"), after the figma-squircle package: each corner eases out of the
 * straight edge through a curve, a short arc and a curve, instead of a plain quarter circle. 0.6 is iOS's smoothing.
 */
class Squircle(
    private val topStart: Dp,
    private val topEnd: Dp = topStart,
    private val bottomEnd: Dp = topStart,
    private val bottomStart: Dp = topStart,
    private val smoothing: Float = 0.6f,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val ltr = layoutDirection == LayoutDirection.Ltr
        val px = { r: Dp -> with(density) { r.toPx() } }
        val tl = px(if (ltr) topStart else topEnd)
        val tr = px(if (ltr) topEnd else topStart)
        val br = px(if (ltr) bottomEnd else bottomStart)
        val bl = px(if (ltr) bottomStart else bottomEnd)
        val w = size.width
        val h = size.height
        val budget = min(w, h) / 2
        val path = Path()
        val ptr = corner(tr, budget)
        val pbr = corner(br, budget)
        val pbl = corner(bl, budget)
        val ptl = corner(tl, budget)

        path.moveTo(w - ptr.p, 0f)
        // Top right: along the top, round down the right side.
        ptr.run {
            if (r > 0) {
                path.relativeCubicTo(a, 0f, a + b, 0f, a + b + c, d)
                path.arcTo(Rect(w - 2 * r, 0f, w, 2 * r), -45f - arc / 2, arc, false)
                path.relativeCubicTo(d, c, d, b + c, d, a + b + c)
            }
        }
        path.lineTo(w, h - pbr.p)
        pbr.run {
            if (r > 0) {
                path.relativeCubicTo(0f, a, 0f, a + b, -d, a + b + c)
                path.arcTo(Rect(w - 2 * r, h - 2 * r, w, h), 45f - arc / 2, arc, false)
                path.relativeCubicTo(-c, d, -(b + c), d, -(a + b + c), d)
            }
        }
        path.lineTo(pbl.p, h)
        pbl.run {
            if (r > 0) {
                path.relativeCubicTo(-a, 0f, -(a + b), 0f, -(a + b + c), -d)
                path.arcTo(Rect(0f, h - 2 * r, 2 * r, h), 135f - arc / 2, arc, false)
                path.relativeCubicTo(-d, -c, -d, -(b + c), -d, -(a + b + c))
            }
        }
        path.lineTo(0f, ptl.p)
        ptl.run {
            if (r > 0) {
                path.relativeCubicTo(0f, -a, 0f, -(a + b), d, -(a + b + c))
                path.arcTo(Rect(0f, 0f, 2 * r, 2 * r), 225f - arc / 2, arc, false)
                path.relativeCubicTo(c, -d, b + c, -d, a + b + c, -d)
            }
        }
        path.close()
        return Outline.Generic(path)
    }

    private class Corner(val r: Float, val p: Float, val a: Float, val b: Float, val c: Float, val d: Float, val arc: Float)

    /** figma-squircle's getPathParamsForCorner, without preserveSmoothing: smoothing gives way when the side is short. */
    private fun corner(radius: Float, budget: Float): Corner {
        val r = min(radius, budget)
        if (r <= 0f) return Corner(0f, 0f, 0f, 0f, 0f, 0f, 0f)
        val smooth = min(smoothing, budget / r - 1).coerceAtLeast(0f)
        val p = min((1 + smooth) * r, budget)
        val arcMeasure = 90 * (1 - smooth)
        val arcSection = sin(rad(arcMeasure / 2)) * r * sqrt(2f)
        val alpha = (90 - arcMeasure) / 2
        val p3ToP4 = r * tan(rad(alpha / 2))
        val beta = 45 * smooth
        val c = p3ToP4 * cos(rad(beta))
        val d = c * tan(rad(beta))
        val b = (p - arcSection - c - d) / 3
        return Corner(r, p, 2 * b, b, c, d, arcMeasure)
    }

    private fun rad(deg: Float) = Math.toRadians(deg.toDouble()).toFloat()

    override fun equals(other: Any?) = other is Squircle && other.topStart == topStart && other.topEnd == topEnd &&
        other.bottomEnd == bottomEnd && other.bottomStart == bottomStart && other.smoothing == smoothing

    override fun hashCode() = listOf(topStart, topEnd, bottomEnd, bottomStart, smoothing).hashCode()
}

/** A squircle with every corner the same. */
fun squircle(radius: Dp) = Squircle(radius)

/** A pill: the ends fully round. */
val Pill = Squircle(999.dp, smoothing = 0f)
