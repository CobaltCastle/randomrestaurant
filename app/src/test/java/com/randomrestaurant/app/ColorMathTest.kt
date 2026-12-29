package com.randomrestaurant.app

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColorMathTest {
    private val wheel = WheelGeometry(1000f)
    private val orange = Hsv(38f, 1f, 1f)

    @Test
    fun everyColorSurvivesTheTripThroughHsvAndTheTriangle() {
        val steps = (0..255 step 5) + listOf(1, 127, 128, 254)
        for (r in steps) for (g in steps) for (b in steps) {
            val argb = rgbToArgb(r, g, b)
            val hsv = Hsv.of(argb)
            assertEquals(argb, hsv.toArgb())
            assertEquals(argb, wheel.shadeAt(wheel.shadeHandle(hsv), hsv).toArgb())
        }
    }

    @Test
    fun greysKeepTheHueAndBlackTheSaturation() {
        assertEquals(38f, orange.changedTo(0xFF808080.toInt()).hue)
        assertEquals(Hsv(38f, 1f, 0f), orange.changedTo(0xFF000000.toInt()))
        assertEquals(Hsv(38f, 1f, 0f), wheel.shadeAt(wheel.blackCorner, orange))
    }

    @Test
    fun ringStartsWithRedAtTheRightAndRunsClockwise() {
        assertEquals(0f, wheel.hueAt(Offset(1000f, 500f)), 0.01f)
        assertEquals(90f, wheel.hueAt(Offset(500f, 1000f)), 0.01f)
        assertEquals(180f, wheel.hueAt(Offset(0f, 500f)), 0.01f)
        assertEquals(270f, wheel.hueAt(Offset(500f, 0f)), 0.01f)
        assertEquals(38f, wheel.hueAt(wheel.hueHandle(orange)), 0.01f)
    }

    @Test
    fun triangleCornersAreTheHueWhiteAndBlack() {
        assertEquals(orange.toArgb(), wheel.shadeAt(wheel.hueCorner, orange).toArgb())
        assertEquals(0xFFFFFFFF.toInt(), wheel.shadeAt(wheel.whiteCorner, orange).toArgb())
        assertEquals(0xFF000000.toInt(), wheel.shadeAt(wheel.blackCorner, orange).toArgb())
    }

    @Test
    fun draggingOutsideTheTriangleSticksToItsEdge() {
        // Past the hue corner, and straight left of the white-black side: a middle grey.
        assertEquals(orange.toArgb(), wheel.shadeAt(Offset(2000f, 500f), orange).toArgb())
        assertEquals(0xFF808080.toInt(), wheel.shadeAt(Offset(-500f, 500f), orange).toArgb())
    }

    @Test
    fun touchesPickTheRingOrTheTriangle() {
        val grey = Hsv(0f, 0f, 0.5f)
        assertEquals(WheelPart.HUE, wheel.partAt(Offset(960f, 500f), grey))
        assertEquals(WheelPart.SHADE, wheel.partAt(Offset(500f, 500f), grey))
        assertNull(wheel.partAt(Offset(5f, 5f), grey))
        // Just past the hue corner is the ring, unless the triangle's handle is there.
        val pastCorner = wheel.hueCorner + Offset(10f, 0f)
        assertEquals(WheelPart.HUE, wheel.partAt(pastCorner, grey))
        assertEquals(WheelPart.SHADE, wheel.partAt(pastCorner, orange))
    }

    @Test
    fun readsHex() {
        assertEquals(0xFF7446C4.toInt(), parseHex("7446C4"))
        assertEquals(0xFF7446C4.toInt(), parseHex(" #7446c4 "))
        assertEquals("00A0FF", hexOf(0xFF00A0FF.toInt()))
        listOf("", "744", "7446C", "7446CG", "+446C4", "FF7446C4").forEach { assertNull(it, parseHex(it)) }
    }

    @Test
    fun readsRgb() {
        assertEquals(0xFF7446C4.toInt(), parseRgb("116", "70", "196"))
        assertNull(parseRgb("256", "0", "0"))
        assertNull(parseRgb("", "0", "0"))
    }
}
