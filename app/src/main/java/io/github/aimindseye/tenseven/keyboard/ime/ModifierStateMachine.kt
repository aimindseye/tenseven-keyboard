package io.github.aimindseye.tenseven.keyboard.ime

import android.os.SystemClock
import android.view.KeyEvent

enum class KeyModState {
    OFF,
    ONE_SHOT,
    LOCKED,
    CHORDING,
}

data class ModSnapshot(
    val shift: KeyModState = KeyModState.OFF,
    val alt: KeyModState = KeyModState.OFF,
    val sym: KeyModState = KeyModState.OFF,
)

class ModifierStateMachine(
    private val doubleTapWindowMs: Long = 320L,
) {
    var shiftState = KeyModState.OFF
        private set
    var altState = KeyModState.OFF
        private set
    var symState = KeyModState.OFF
        private set

    private var lastShiftTap = 0L
    private var lastAltTap = 0L
    private var lastSymTap = 0L

    private var shiftChordUsed = false
    private var altChordUsed = false
    private var symChordUsed = false

    fun snapshot(): ModSnapshot = ModSnapshot(shiftState, altState, symState)

    fun armOneShotShift() {
        if (shiftState == KeyModState.OFF) {
            shiftState = KeyModState.ONE_SHOT
        }
    }

    fun onModifierDown(
        keyCode: Int,
        repeatCount: Int,
    ): Boolean {
        if (repeatCount > 0) return true // Ignore hardware key repeat on modifiers
        val now = SystemClock.uptimeMillis()

        return when (keyCode) {
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> {
                shiftChordUsed = false
                shiftState = nextDownState(shiftState, now, lastShiftTap)
                lastShiftTap = now
                true
            }

            KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_ALT_LEFT -> {
                altChordUsed = false
                altState = nextDownState(altState, now, lastAltTap)
                lastAltTap = now
                true
            }

            KeyEvent.KEYCODE_SYM -> {
                symChordUsed = false
                symState = nextDownState(symState, now, lastSymTap)
                lastSymTap = now
                true
            }

            else -> {
                false
            }
        }
    }

    fun onModifierUp(keyCode: Int): Boolean =
        when (keyCode) {
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> {
                if (shiftState == KeyModState.CHORDING) {
                    shiftState = if (shiftChordUsed) KeyModState.OFF else KeyModState.ONE_SHOT
                }
                true
            }

            KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_ALT_LEFT -> {
                if (altState == KeyModState.CHORDING) {
                    altState = if (altChordUsed) KeyModState.OFF else KeyModState.ONE_SHOT
                }
                true
            }

            KeyEvent.KEYCODE_SYM -> {
                if (symState == KeyModState.CHORDING) {
                    symState = if (symChordUsed) KeyModState.OFF else KeyModState.ONE_SHOT
                }
                true
            }

            else -> {
                false
            }
        }

    fun consumeActiveOneShots() {
        if (shiftState == KeyModState.CHORDING) shiftChordUsed = true
        if (altState == KeyModState.CHORDING) altChordUsed = true
        if (symState == KeyModState.CHORDING) symChordUsed = true

        if (shiftState == KeyModState.ONE_SHOT) shiftState = KeyModState.OFF
        if (altState == KeyModState.ONE_SHOT) altState = KeyModState.OFF
        if (symState == KeyModState.ONE_SHOT) symState = KeyModState.OFF
    }

    fun resetAll() {
        shiftState = KeyModState.OFF
        altState = KeyModState.OFF
        symState = KeyModState.OFF
    }

    private fun nextDownState(
        current: KeyModState,
        now: Long,
        lastTap: Long,
    ): KeyModState =
        when {
            current == KeyModState.LOCKED -> KeyModState.OFF
            now - lastTap <= doubleTapWindowMs -> KeyModState.LOCKED
            else -> KeyModState.CHORDING
        }
}
