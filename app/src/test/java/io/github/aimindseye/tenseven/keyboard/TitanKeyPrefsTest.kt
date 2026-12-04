package io.github.aimindseye.tenseven.keyboard

import io.github.aimindseye.tenseven.keyboard.engine.HoldLetter
import io.github.aimindseye.tenseven.keyboard.engine.TitanKeyPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TitanKeyPrefsTest {
    @Test
    fun substitutionsRoundTripEvenWithNewlinesAndEquals() {
        val original = mapOf("sig" to "Line one\nLine two = ok", "omw" to "On my way!")
        val parsed = TitanKeyPrefs.parseSubstitutions(TitanKeyPrefs.serializeSubstitutions(original))
        assertEquals(original, parsed)
    }

    @Test
    fun badTriggersAndHugeExpansionsAreDropped() {
        val clean =
            TitanKeyPrefs.sanitize(
                mapOf("ok" to "x", "has space" to "y", "" to "z", "toolongtriggerword12345" to "w", "e" to ""),
            )
        assertEquals(setOf("ok"), clean.keys)
        val big = TitanKeyPrefs.sanitize(mapOf("a" to "x".repeat(TitanKeyPrefs.MAX_EXPANSION + 50)))
        assertEquals(TitanKeyPrefs.MAX_EXPANSION, big.getValue("a").length)
    }

    @Test
    fun corruptStoredDataFallsBackInsteadOfCrashing() {
        assertNull(TitanKeyPrefs.parseSubstitutions("not json"))
        assertNull(TitanKeyPrefs.parseSubstitutions(null))
    }

    @Test
    fun holdLetterKeepsTheOldCapitalSettingAndReadsNewChoices() {
        assertEquals(HoldLetter.CAPITAL, HoldLetter.decode(null, legacyCapital = true))
        assertEquals(HoldLetter.NOTHING, HoldLetter.decode(null, legacyCapital = false))
        assertEquals(HoldLetter.SYMBOL, HoldLetter.decode("symbol", legacyCapital = false))
        assertEquals(HoldLetter.CAPITAL, HoldLetter.decode("garbage", legacyCapital = true))
    }
}
