package io.github.aimindseye.tenseven.keyboard

import io.github.aimindseye.tenseven.keyboard.ime.WordEdit
import org.junit.Assert.assertEquals
import org.junit.Test

class WordEditTest {
    @Test
    fun deletesTheLastWordAndTrailingSpaces() {
        assertEquals(5, WordEdit.lengthOfWordBeforeCursor("hello world"))
        assertEquals(7, WordEdit.lengthOfWordBeforeCursor("hello world  "))
        assertEquals(5, WordEdit.lengthOfWordBeforeCursor("hello"))
    }

    @Test
    fun stopsAtLineBreaksAndHandlesEmptyOrSpacesOnly() {
        assertEquals(3, WordEdit.lengthOfWordBeforeCursor("first line\nend"))
        assertEquals(0, WordEdit.lengthOfWordBeforeCursor(""))
        assertEquals(3, WordEdit.lengthOfWordBeforeCursor("   "))
    }

    @Test
    fun previousWordIsTheWordBeforeTheOneBeingTyped() {
        assertEquals("thank", WordEdit.previousWord("Well, thank yo", "yo"))
        assertEquals("don't", WordEdit.previousWord("I don't ", ""))
        assertEquals(null, WordEdit.previousWord("Done. Th", "Th"))
        assertEquals(null, WordEdit.previousWord("one,two", "two"))
        assertEquals(null, WordEdit.previousWord("line\nnext", "next"))
        assertEquals(null, WordEdit.previousWord("hi", "hi"))
        assertEquals(null, WordEdit.previousWord("mismatch", "other"))
    }

    @Test
    fun onlyTheWordIGetsACapital() {
        assertEquals("I", WordEdit.capitalI("i"))
        assertEquals("I'm", WordEdit.capitalI("i'm"))
        assertEquals("I’ll", WordEdit.capitalI("i’ll"))
        assertEquals(null, WordEdit.capitalI("I"))
        assertEquals(null, WordEdit.capitalI("in"))
        assertEquals(null, WordEdit.capitalI("is"))
    }

    @Test
    fun theSpaceAfterAPickedWordGoesBeforePunctuation() {
        assertEquals(true, WordEdit.dropsSpaceBefore(".", "o ", frenchSpacing = false))
        assertEquals(true, WordEdit.dropsSpaceBefore("?", "o ", frenchSpacing = false))
        assertEquals(false, WordEdit.dropsSpaceBefore("?", "o ", frenchSpacing = true))
        assertEquals(true, WordEdit.dropsSpaceBefore(",", "o ", frenchSpacing = true))
        assertEquals(false, WordEdit.dropsSpaceBefore(".", "o  ".takeLast(2), frenchSpacing = false))
        assertEquals(false, WordEdit.dropsSpaceBefore(".", ". ", frenchSpacing = false))
        assertEquals(false, WordEdit.dropsSpaceBefore("(", "o ", frenchSpacing = false))
        assertEquals(false, WordEdit.dropsSpaceBefore(".", null, frenchSpacing = false))
    }
}
