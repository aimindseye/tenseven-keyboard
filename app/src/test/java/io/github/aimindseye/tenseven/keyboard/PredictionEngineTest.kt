package io.github.aimindseye.tenseven.keyboard

import io.github.aimindseye.tenseven.keyboard.engine.PredictionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PredictionEngineTest {
    private fun engine(file: File? = null) = PredictionEngine(file, baseWords = listOf("thanks", "that", "the", "them", "this"))

    @Test
    fun prefixResultsAreOrderedForTheThreeSlotBar() {
        val out = engine().predict("th")
        assertEquals(3, out.size)
        // [second best, BEST, third best]; base list order is frequency order, so "thanks" is best.
        assertEquals("thanks", out[1])
    }

    @Test
    fun emptyAndUnknownPrefixGiveNoSuggestions() {
        val e = engine()
        assertTrue(e.predict("").isEmpty())
        assertTrue(e.predict("zzzz").isEmpty())
    }

    @Test
    fun casingFollowsWhatWasTyped() {
        val e = engine()
        assertEquals("Thanks", e.predict("Th")[1])
        assertEquals("THANKS", e.predict("TH")[1])
    }

    @Test
    fun adjacentKeyTyposStillFindTheWord() {
        // 'r' is next to 't' on the Titan 2 layout.
        assertTrue(engine().predict("rhe").contains("the"))
    }

    @Test
    fun learningAddsWordsButOnlyLettersAndNeverPersistsUntilAsked() {
        val dir =
            java.nio.file.Files
                .createTempDirectory("tk")
                .toFile()
        val file = File(dir, "words.tsv")
        val e = engine(file)
        e.learnWord("zebra")
        e.learnWord("p@ss1")
        e.learnWord("a")
        assertEquals(1, e.learnedCount())
        assertTrue(e.predict("zeb").contains("zebra"))
        assertTrue(!file.exists())
        e.persist()
        assertTrue(file.readText().contains("zebra"))
        assertEquals(1, engine(file).learnedCount())
    }

    @Test
    fun clearLearnedForgetsEverything() {
        val dir =
            java.nio.file.Files
                .createTempDirectory("tk")
                .toFile()
        val file = File(dir, "words.tsv")
        val e = engine(file)
        e.learnWord("zebra")
        e.persist()
        e.clearLearned()
        assertEquals(0, e.learnedCount())
        assertTrue(e.predict("zeb").none { it == "zebra" })
        assertTrue(!file.exists())
    }

    @Test
    fun learnedListIsCapped() {
        val e = engine()
        for (i in 0 until PredictionEngine.MAX_LEARNED + 50) {
            e.learnWord("w" + "abcdefghij".repeat(1) + "x".repeat(2) + toLetters(i))
        }
        assertEquals(PredictionEngine.MAX_LEARNED, e.learnedCount())
    }

    private fun toLetters(n: Int): String {
        var x = n
        val sb = StringBuilder()
        do {
            sb.append('a' + x % 26)
            x /= 26
        } while (x > 0)
        return sb.toString()
    }
}
