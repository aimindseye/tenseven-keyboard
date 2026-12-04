package io.github.aimindseye.tenseven.keyboard

import io.github.aimindseye.tenseven.keyboard.engine.Lexicon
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

    @Test
    fun contractionsAndCapitalisedWordsAreFoundWithoutTheApostrophe() {
        val e = PredictionEngine(baseWords = listOf("I", "don't", "done", "I'm", "image"))
        assertEquals("don't", e.predict("dont")[1])
        assertEquals("I'm", e.predict("im")[1])
        assertEquals("I", e.predict("i")[1])
    }

    @Test
    fun aLearnedPairLiftsTheNextWord() {
        val e = PredictionEngine(baseWords = listOf("your", "you"))
        assertEquals("your", e.predict("yo", previous = "thank")[1])
        repeat(3) { e.learnWord("you", previous = "thank") }
        assertEquals("you", e.predict("yo", previous = "thank")[1])
        // Only after "thank": elsewhere the list order still wins.
        e.learnWord("your")
        e.learnWord("your")
        e.learnWord("your")
        e.learnWord("your")
        assertEquals("your", e.predict("yo", previous = "see")[1])
    }

    @Test
    fun learningATypedContractionBoostsTheListedForm() {
        val e = PredictionEngine(baseWords = listOf("done", "don't"))
        repeat(5) { e.learnWord("dont") }
        assertEquals(0, e.predict("don").count { it == "dont" })
        assertEquals("don't", e.predict("don")[1])
    }

    @Test
    fun pairsArePersistedAndCleared() {
        val dir =
            java.nio.file.Files
                .createTempDirectory("tk")
                .toFile()
        val file = File(dir, "words.tsv")
        val e = PredictionEngine(file, baseWords = listOf("your", "you"))
        repeat(3) { e.learnWord("you", previous = "thank") }
        e.persist()
        val pairs = File(dir, PredictionEngine.PAIR_FILE_NAME)
        assertTrue(pairs.readText().contains("thank you"))
        val reloaded = PredictionEngine(file, baseWords = listOf("your", "you"))
        assertEquals("you", reloaded.predict("yo", previous = "thank")[1])
        e.clearLearned()
        assertTrue(!pairs.exists())
    }

    @Test
    fun theFullListIsInstalledWithoutLosingLearnedWords() {
        val e = engine()
        e.learnWord("zebra")
        e.setBase(Lexicon.parse(sequenceOf("hello\t200", "help\t180", "bad line", "x\t999")))
        assertEquals("hello", e.predict("hel")[1])
        assertTrue(e.predict("zeb").contains("zebra"))
        assertTrue(e.predict("tha").none { it == "thanks" })
    }

    @Test
    fun typosOnTheFirstLetterAreFoundToo() {
        val e = PredictionEngine(baseWords = listOf("water", "what"))
        // 'q' is next to 'w'.
        assertTrue(e.predict("qater").contains("water"))
    }

    @Test
    fun theBundledWordListGivesUsefulSuggestions() {
        val lexicon = File("src/main/res/raw/words_en.tsv").useLines { Lexicon.parse(it, PredictionEngine.CORE_WORDS) }
        assertTrue(lexicon.size >= 50_000)
        val e = PredictionEngine()
        e.setBase(lexicon)
        assertEquals("don't", e.predict("dont")[1])
        assertEquals("I", e.predict("i")[1])
        assertEquals("The", e.predict("The")[1])
        assertTrue(e.predict("tomorow").contains("tomorrow"))
        assertTrue(e.predict("kotl").contains("kotlin"))
        val start = System.nanoTime()
        repeat(200) { e.predict("qater") }
        // Typo matching scans only nearby first letters: well under a millisecond a key on a desktop JVM.
        assertTrue((System.nanoTime() - start) / 200 < 20_000_000)
    }

    @Test
    fun keysIgnoreAccents() {
        assertEquals("senor", Lexicon.keyOf("Señor"))
        assertEquals("strasse", Lexicon.keyOf("Straße"))
        assertEquals("coeur", Lexicon.keyOf("cœur"))
        assertEquals("ecole", Lexicon.keyOf("école"))
        assertEquals("aujourdhui", Lexicon.keyOf("aujourd'hui"))
    }

    @Test
    fun otherLanguagesAreFoundWithoutTypingAccents() {
        val lines =
            listOf("en", "es", "fr", "de")
                .asSequence()
                .flatMap { File("src/main/res/raw/words_$it.tsv").readLines() }
        val e = PredictionEngine()
        e.setBase(Lexicon.parse(lines, PredictionEngine.CORE_WORDS))
        assertTrue(e.predict("senor").contains("señor"))
        assertTrue(e.predict("fur").contains("für"))
        assertTrue(e.predict("ecole").contains("école"))
        assertTrue(e.predict("haus").contains("Haus"))
        assertTrue(e.predict("Senor").contains("Señor"))
        // English stays on top for English words.
        assertEquals("the", e.predict("the")[1])
        assertEquals("don't", e.predict("dont")[1])
    }

    @Test
    fun britishListPutsUkSpellingFirst() {
        val lexicon =
            File("src/main/res/raw/words_en_gb.tsv").useLines { Lexicon.parse(it, PredictionEngine.CORE_WORDS) }
        val e = PredictionEngine()
        e.setBase(lexicon)
        assertEquals("colour", e.predict("colo")[1])
        assertTrue(e.predict("organis").contains("organisation"))
        assertTrue(e.predict("organiz").none { it.startsWith("organiz") })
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
