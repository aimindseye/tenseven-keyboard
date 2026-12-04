package io.github.aimindseye.tenseven.keyboard.ime

import kotlin.math.abs

/** Which third of the keyboard's touch surface a gesture started in. */
enum class PadZone { LEFT, CENTER, RIGHT }

sealed class PadGesture {
    /** Quick swipe up: pick the word suggestion in [zone]. */
    data class FlickUp(
        val zone: PadZone,
    ) : PadGesture()

    /** Quick swipe left: delete the previous word. */
    data object SwipeLeft : PadGesture()
}

/**
 * Turns the keyboard touch surface's finger samples into [PadGesture]s. Pure Kotlin: no Android types, so it is unit
 * tested on the JVM. Coordinates are normalised to 0..1 across the surface (the caller divides by the device's
 * reported axis range), so the thresholds do not depend on the phone.
 *
 * A gesture is one finger down, moves, up. It is only reported on lift, and only if it was quick and clearly
 * vertical (flick) or horizontal (swipe). Touches that begin right after a key press are ignored: thumbs resting on
 * the keys graze the surface while typing.
 */
class TouchpadGestureRecognizer(
    private val keyGuardMs: Long = KEY_GUARD_MS,
    private val maxDurationMs: Long = MAX_DURATION_MS,
) {
    private var down = false
    private var ignored = false
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var startTime = 0L
    private var lastKeyTime = Long.MIN_VALUE

    /** True from a finger touching the surface until it lifts (or the gesture is ignored). */
    val inGesture: Boolean get() = down && !ignored

    /** Call for every hardware key press, so touches just after typing are ignored. */
    fun onKey(timeMs: Long) {
        lastKeyTime = timeMs
    }

    fun onDown(
        x: Float,
        y: Float,
        timeMs: Long,
    ) {
        down = true
        ignored = lastKeyTime != Long.MIN_VALUE && timeMs - lastKeyTime < keyGuardMs
        startX = x
        startY = y
        lastX = x
        lastY = y
        startTime = timeMs
    }

    fun onMove(
        x: Float,
        y: Float,
    ) {
        if (!down) return
        lastX = x
        lastY = y
    }

    fun onCancel() {
        down = false
        ignored = false
    }

    /** Finger lifted at ([x], [y]): returns the gesture, or null if this was not one. */
    fun onUp(
        x: Float,
        y: Float,
        timeMs: Long,
    ): PadGesture? {
        if (!down) return null
        val wasIgnored = ignored
        down = false
        ignored = false
        if (wasIgnored || timeMs - startTime > maxDurationMs) return null

        val dx = x - startX
        val dy = y - startY
        return when {
            dy <= -MIN_FLICK_UP && abs(dy) > abs(dx) * FLICK_RATIO -> {
                PadGesture.FlickUp(zoneOf(startX))
            }

            dx <= -MIN_SWIPE_LEFT && abs(dx) > abs(dy) * SWIPE_RATIO -> {
                PadGesture.SwipeLeft
            }

            else -> {
                null
            }
        }
    }

    companion object {
        const val KEY_GUARD_MS = 250L
        const val MAX_DURATION_MS = 350L
        const val MIN_FLICK_UP = 0.24f
        const val MIN_SWIPE_LEFT = 0.28f
        const val FLICK_RATIO = 1.25f
        const val SWIPE_RATIO = 1.35f
        private const val LEFT_END = 0.34f
        private const val CENTER_END = 0.67f

        fun zoneOf(normX: Float): PadZone =
            when {
                normX < LEFT_END -> PadZone.LEFT
                normX < CENTER_END -> PadZone.CENTER
                else -> PadZone.RIGHT
            }
    }
}
