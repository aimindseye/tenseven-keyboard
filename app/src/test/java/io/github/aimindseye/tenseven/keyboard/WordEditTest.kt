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
}
