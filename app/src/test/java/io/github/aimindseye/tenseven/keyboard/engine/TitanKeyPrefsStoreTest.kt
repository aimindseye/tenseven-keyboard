package io.github.aimindseye.tenseven.keyboard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitanKeyPrefsStoreTest {
    private val prefs = TitanKeyPrefs(FakeSharedPreferences())

    @Test
    fun typingFixesAreOnAndBritishSpellingOffByDefault() {
        assertTrue(prefs.autoFix)
        assertFalse(prefs.britishSpelling)
        assertEquals(setOf("en"), prefs.languages)
    }

    @Test
    fun choicesAreKept() {
        prefs.autoFix = false
        prefs.britishSpelling = true
        prefs.languages = setOf("fr", "en", "xx")
        assertFalse(prefs.autoFix)
        assertTrue(prefs.britishSpelling)
        assertEquals(listOf("en", "fr"), prefs.languages.toList())
    }
}
