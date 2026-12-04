package io.github.aimindseye.tenseven.keyboard

import io.github.aimindseye.tenseven.keyboard.ime.PadGesture
import io.github.aimindseye.tenseven.keyboard.ime.PadZone
import io.github.aimindseye.tenseven.keyboard.ime.TouchpadGestureRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadGestureRecognizerTest {
    private fun swipe(
        r: TouchpadGestureRecognizer,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        t0: Long = 1000,
        ms: Long = 150,
    ): PadGesture? {
        r.onDown(x0, y0, t0)
        r.onMove((x0 + x1) / 2, (y0 + y1) / 2)
        return r.onUp(x1, y1, t0 + ms)
    }

    @Test
    fun flickUpPicksTheZoneWhereItStarted() {
        assertEquals(PadGesture.FlickUp(PadZone.LEFT), swipe(TouchpadGestureRecognizer(), 0.15f, 0.8f, 0.16f, 0.3f))
        assertEquals(PadGesture.FlickUp(PadZone.CENTER), swipe(TouchpadGestureRecognizer(), 0.5f, 0.8f, 0.5f, 0.3f))
        assertEquals(PadGesture.FlickUp(PadZone.RIGHT), swipe(TouchpadGestureRecognizer(), 0.85f, 0.8f, 0.84f, 0.3f))
    }

    @Test
    fun quickLeftSwipeIsDeleteWord() {
        assertEquals(PadGesture.SwipeLeft, swipe(TouchpadGestureRecognizer(), 0.9f, 0.5f, 0.3f, 0.52f))
    }

    @Test
    fun slowShortOrDiagonalMovesAreNotGestures() {
        assertNull(swipe(TouchpadGestureRecognizer(), 0.5f, 0.8f, 0.5f, 0.3f, ms = 900))
        assertNull(swipe(TouchpadGestureRecognizer(), 0.5f, 0.6f, 0.5f, 0.5f))
        assertNull(swipe(TouchpadGestureRecognizer(), 0.8f, 0.8f, 0.5f, 0.5f))
        assertNull(swipe(TouchpadGestureRecognizer(), 0.3f, 0.5f, 0.8f, 0.5f)) // rightwards does nothing
    }

    @Test
    fun touchesRightAfterTypingAreIgnored() {
        val r = TouchpadGestureRecognizer()
        r.onKey(950)
        assertNull(swipe(r, 0.5f, 0.8f, 0.5f, 0.3f, t0 = 1000))
        assertFalse(r.inGesture)
        // Later, with no key in between, the same swipe counts.
        assertEquals(PadGesture.FlickUp(PadZone.CENTER), swipe(r, 0.5f, 0.8f, 0.5f, 0.3f, t0 = 5000))
    }

    @Test
    fun cancelAndStrayUpDoNothing() {
        val r = TouchpadGestureRecognizer()
        assertNull(r.onUp(0.5f, 0.2f, 100))
        r.onDown(0.5f, 0.8f, 1000)
        assertTrue(r.inGesture)
        r.onCancel()
        assertFalse(r.inGesture)
        assertNull(r.onUp(0.5f, 0.2f, 1100))
    }
}
