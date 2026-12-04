package io.github.aimindseye.tenseven.keyboard

import io.github.aimindseye.tenseven.keyboard.engine.EmojiIndex
import io.github.aimindseye.tenseven.keyboard.engine.EmojiUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmojiIndexTest {
    private val index =
        EmojiIndex(
            EmojiIndex.parse(
                sequenceOf(
                    "😂\t0\tface with tears of joy\tface with tears of joy haha lol laugh",
                    "🔥\t0\tfire\tfire flame hot lit",
                    "👋\t1\twaving hand\twaving hand bye hello wave",
                    "❤️\t0\tred heart\tred heart love",
                    "broken line",
                ),
            ),
        )

    @Test
    fun searchUsesTheUnicodeSearchWords() {
        assertEquals(listOf("😂"), index.search("lol"))
        assertEquals("🔥", index.search("lit")[0])
        assertEquals(listOf("❤️"), index.search("love red"))
        assertTrue(index.search("zzz").isEmpty())
    }

    @Test
    fun skinToneGoesAfterTheFirstCodePoint() {
        assertEquals("👋🏽", EmojiIndex.applyTone("👋", 3))
        assertEquals("👋", EmojiIndex.applyTone("👋", 0))
        // A variation selector after the first code point is dropped, as Unicode's toned sequences do.
        assertEquals("☝🏿", EmojiIndex.applyTone("☝️", 5))
        assertEquals("👋🏻", index.search("wave", tone = 1)[0])
        assertEquals("🔥", index.search("fire", tone = 1)[0])
    }

    @Test
    fun usageRanksTheQuickRowAndDecays() {
        val usage = EmojiUsage()
        repeat(3) { usage.record("🔥") }
        usage.record("😂")
        assertEquals(listOf("🔥", "😂", "👍"), usage.top(3, listOf("👍", "🔥")))
        val restored = EmojiUsage(usage.serialize())
        assertEquals(3, restored.count("🔥"))
        repeat(EmojiUsage.MAX_TRACKED + 10) { restored.record("x$it") }
        assertTrue(restored.top(100, emptyList()).size <= EmojiUsage.MAX_TRACKED)
    }

    @Test
    fun theBundledListParsesWithSearchWordsAndTones() {
        val entries = File("src/main/res/raw/emoji_en.tsv").useLines { EmojiIndex.parse(it) }
        assertTrue(entries.size > 1800)
        val bundled = EmojiIndex(entries)
        assertTrue(bundled.search("lol").contains("😂"))
        assertEquals("🔥", bundled.search("fire")[0])
        assertTrue(entries.first { it.glyph == "👋" }.toneable)
        assertTrue(entries.none { e -> e.glyph.codePoints().anyMatch { it in 0x1F3FB..0x1F3FF } })
    }
}
