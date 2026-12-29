package com.randomrestaurant.app

import androidx.compose.ui.geometry.Offset
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A color as [hue] in degrees (0 until 360), with [saturation] and [value] from 0 to 1. */
data class Hsv(val hue: Float, val saturation: Float, val value: Float) {
    /** This color as opaque ARGB. */
    fun toArgb(): Int {
        fun channel(n: Int): Int {
            val k = (n + hue / 60f) % 6f
            val c = value - value * saturation * minOf(k, 4f - k).coerceIn(0f, 1f)
            return (c * 255f).roundToInt().coerceIn(0, 255)
        }
        return rgbToArgb(channel(5), channel(3), channel(1))
    }

    /**
     * [argb] as HSV. Greys have no hue and black has no saturation either, so those keep
     * this color's, and the handles don't jump when the shade passes through them.
     */
    fun changedTo(argb: Int): Hsv {
        val r = argb.red / 255f
        val g = argb.green / 255f
        val b = argb.blue / 255f
        val max = maxOf(r, g, b)
        val range = max - minOf(r, g, b)
        if (max == 0f) return copy(value = 0f)
        if (range == 0f) return copy(saturation = 0f, value = max)
        val sixth = when (max) {
            r -> (g - b) / range
            g -> (b - r) / range + 2f
            else -> (r - g) / range + 4f
        }
        return Hsv((sixth * 60f + 360f) % 360f, range / max, max)
    }

    companion object {
        fun of(argb: Int): Hsv = Hsv(0f, 0f, 0f).changedTo(argb)
    }
}

val Int.red: Int get() = (this shr 16) and 0xFF
val Int.green: Int get() = (this shr 8) and 0xFF
val Int.blue: Int get() = this and 0xFF

fun rgbToArgb(red: Int, green: Int, blue: Int): Int =
    (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

/** The color as six hex digits, e.g. "7446C4". */
fun hexOf(argb: Int): String = "%06X".format(java.util.Locale.ROOT, argb and 0xFFFFFF)

/** Reads "7446C4" or "#7446C4", in either case, as opaque ARGB. Null if it isn't a full color. */
fun parseHex(text: String): Int? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6 || digits.any { it !in '0'..'9' && it.lowercaseChar() !in 'a'..'f' }) return null
    return (0xFF shl 24) or digits.toInt(16)
}

/** Reads the three RGB fields as opaque ARGB. Null if any isn't a whole number from 0 to 255. */
fun parseRgb(red: String, green: String, blue: String): Int? {
    val (r, g, b) = listOf(red, green, blue).map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return null }
    return rgbToArgb(r, g, b)
}

/**
 * Where things are on a color wheel drawn in a square of [size] pixels: a ring of hues, with
 * red at the right and running clockwise, around a triangle whose corners are the pure hue
 * (right), white (top left) and black (bottom left).
 */
class WheelGeometry(size: Float) {
    val center = Offset(size / 2f, size / 2f)
    val outerRadius = size / 2f
    val ringWidth = size * 0.092f
    val innerRadius = outerRadius - ringWidth
    val ringHandleRadius = ringWidth * 0.48f
    val shadeHandleRadius = ringWidth * 0.36f

    val hueCorner = onCircle(0f, innerRadius)
    val blackCorner = onCircle(120f, innerRadius)
    val whiteCorner = onCircle(240f, innerRadius)

    private fun onCircle(degrees: Float, radius: Float): Offset {
        val radians = Math.toRadians(degrees.toDouble())
        return center + Offset(cos(radians).toFloat(), sin(radians).toFloat()) * radius
    }

    fun hueHandle(color: Hsv): Offset = onCircle(color.hue, outerRadius - ringWidth / 2f)

    /** The hue in the direction of [point] from the center. */
    fun hueAt(point: Offset): Float {
        val d = point - center
        return (Math.toDegrees(atan2(d.y, d.x).toDouble()).toFloat() + 360f) % 360f
    }

    // A point in the triangle mixes its corners: saturation x value of the hue,
    // (1 - saturation) x value of white, and the rest black.
    fun shadeHandle(color: Hsv): Offset =
        blackCorner +
            (hueCorner - blackCorner) * (color.saturation * color.value) +
            (whiteCorner - blackCorner) * ((1f - color.saturation) * color.value)

    /** [color] with the shade at [point], or at the closest spot in the triangle when it's outside. */
    fun shadeAt(point: Offset, color: Hsv): Hsv {
        val (hue, white) = mixAt(closestInTriangle(point))
        val value = (hue + white).coerceIn(0f, 1f)
        // Saturation makes no difference in black, so keep what it was.
        if (value < 0.001f) return color.copy(value = 0f)
        return color.copy(saturation = (hue / (hue + white)).coerceIn(0f, 1f), value = value)
    }

    /** How much of the hue and white corners are mixed in at [point]; negative parts mean it's outside. */
    private fun mixAt(point: Offset): Pair<Float, Float> {
        val h = hueCorner - blackCorner
        val w = whiteCorner - blackCorner
        val p = point - blackCorner
        val area = cross(h, w)
        return cross(p, w) / area to cross(h, p) / area
    }

    private fun closestInTriangle(point: Offset): Offset {
        val (hue, white) = mixAt(point)
        if (hue >= 0f && white >= 0f && hue + white <= 1f) return point
        return listOf(hueCorner to whiteCorner, whiteCorner to blackCorner, blackCorner to hueCorner)
            .map { (a, b) -> closestOnLine(point, a, b) }
            .minBy { (it - point).getDistanceSquared() }
    }

    private fun closestOnLine(point: Offset, a: Offset, b: Offset): Offset {
        val line = b - a
        val along = (point - a).let { it.x * line.x + it.y * line.y } / line.getDistanceSquared()
        return a + line * along.coerceIn(0f, 1f)
    }

    private fun cross(a: Offset, b: Offset) = a.x * b.y - a.y * b.x

    /** What a finger put down at [point] moves, or null when it's off the wheel. */
    fun partAt(point: Offset, color: Hsv): WheelPart? {
        val distance = (point - center).getDistance()
        return when {
            distance > outerRadius -> null
            distance < innerRadius -> WheelPart.SHADE
            // In a corner of the triangle, its handle overlaps the ring.
            (point - shadeHandle(color)).getDistance() <= shadeHandleRadius -> WheelPart.SHADE
            else -> WheelPart.HUE
        }
    }
}

enum class WheelPart { HUE, SHADE }
