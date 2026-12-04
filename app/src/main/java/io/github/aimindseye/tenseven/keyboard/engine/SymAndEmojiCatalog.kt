package io.github.aimindseye.tenseven.keyboard.engine

import android.content.Context
import android.content.SharedPreferences
import android.view.KeyEvent
import io.github.aimindseye.tenseven.keyboard.R

data class SymKeySpec(
    val keyCode: Int,
    val keyLabel: String,
    val symbol: String,
)

data class EmojiEntry(
    val glyph: String,
    val keywords: String,
    val tokens: List<String>,
)

object SymAndEmojiCatalog {
    val row1 =
        listOf(
            SymKeySpec(KeyEvent.KEYCODE_Q, "Q", "`"),
            SymKeySpec(KeyEvent.KEYCODE_W, "W", "~"),
            SymKeySpec(KeyEvent.KEYCODE_E, "E", "!"),
            SymKeySpec(KeyEvent.KEYCODE_R, "R", "@"),
            SymKeySpec(KeyEvent.KEYCODE_T, "T", "#"),
            SymKeySpec(KeyEvent.KEYCODE_Y, "Y", "$"),
            SymKeySpec(KeyEvent.KEYCODE_U, "U", "%"),
            SymKeySpec(KeyEvent.KEYCODE_I, "I", "^"),
            SymKeySpec(KeyEvent.KEYCODE_O, "O", "&"),
            SymKeySpec(KeyEvent.KEYCODE_P, "P", "*"),
        )

    val row2 =
        listOf(
            SymKeySpec(KeyEvent.KEYCODE_A, "A", "\\"),
            SymKeySpec(KeyEvent.KEYCODE_S, "S", "|"),
            SymKeySpec(KeyEvent.KEYCODE_D, "D", "/"),
            SymKeySpec(KeyEvent.KEYCODE_F, "F", "-"),
            SymKeySpec(KeyEvent.KEYCODE_G, "G", "_"),
            SymKeySpec(KeyEvent.KEYCODE_H, "H", "="),
            SymKeySpec(KeyEvent.KEYCODE_J, "J", "+"),
            SymKeySpec(KeyEvent.KEYCODE_K, "K", "["),
            SymKeySpec(KeyEvent.KEYCODE_L, "L", "]"),
        )

    val row3 =
        listOf(
            SymKeySpec(KeyEvent.KEYCODE_Z, "Z", "<"),
            SymKeySpec(KeyEvent.KEYCODE_X, "X", ">"),
            SymKeySpec(KeyEvent.KEYCODE_C, "C", "("),
            SymKeySpec(KeyEvent.KEYCODE_V, "V", ")"),
            SymKeySpec(KeyEvent.KEYCODE_B, "B", "{"),
            SymKeySpec(KeyEvent.KEYCODE_N, "N", "}"),
            SymKeySpec(KeyEvent.KEYCODE_M, "M", ";"),
        )

    val allRows = listOf(row1, row2, row3)

    val keyCodeToSymbol: Map<Int, String> =
        (row1 + row2 + row3).associate { it.keyCode to it.symbol }

    val topRowKeyCodes =
        listOf(
            KeyEvent.KEYCODE_Q,
            KeyEvent.KEYCODE_W,
            KeyEvent.KEYCODE_E,
            KeyEvent.KEYCODE_R,
            KeyEvent.KEYCODE_T,
            KeyEvent.KEYCODE_Y,
            KeyEvent.KEYCODE_U,
            KeyEvent.KEYCODE_I,
            KeyEvent.KEYCODE_O,
            KeyEvent.KEYCODE_P,
        )

    private val defaultQuickEmojis =
        listOf(
            "👍",
            "😂",
            "🔥",
            "❤️",
            "🙏",
            "🚀",
            "✅",
            "👀",
            "🤔",
            "💯",
        )

    private var prefs: SharedPreferences? = null
    private var catalog: List<EmojiEntry> = emptyList()
    private val recentEmojis = ArrayDeque<String>(10)

    val quickEmojis: List<String>
        get() = buildTopTenDefaults()

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences("titankey_emoji", Context.MODE_PRIVATE)
            loadRecents()
        }
        if (catalog.isEmpty()) {
            catalog = loadFromRawAsset(context)
        }
    }

    private fun loadFromRawAsset(context: Context): List<EmojiEntry> {
        return runCatching {
            context.resources.openRawResource(R.raw.emoji_cldr).bufferedReader().useLines { lines ->
                lines
                    .mapNotNull { line ->
                        val tabIdx = line.indexOf('\t')
                        if (tabIdx <= 0) return@mapNotNull null
                        val glyph = line.substring(0, tabIdx).trim()
                        val kw = line.substring(tabIdx + 1).trim().lowercase()
                        if (glyph.isEmpty() || kw.isEmpty()) return@mapNotNull null
                        EmojiEntry(
                            glyph = glyph,
                            keywords = kw,
                            tokens = kw.split(' ').filter { it.isNotEmpty() },
                        )
                    }.toList()
            }
        }.getOrDefault(emptyList())
    }

    private fun loadRecents() {
        val raw = prefs?.getString("recent_emojis", null) ?: return
        recentEmojis.clear()
        raw
            .split('\t')
            .filter { it.isNotBlank() }
            .take(10)
            .forEach { recentEmojis.addLast(it) }
    }

    fun recordEmojiUsed(glyph: String) {
        if (glyph.isBlank()) return
        recentEmojis.remove(glyph)
        recentEmojis.addFirst(glyph)
        while (recentEmojis.size > 10) {
            recentEmojis.removeLast()
        }
        prefs?.edit()?.putString("recent_emojis", recentEmojis.joinToString("\t"))?.apply()
    }

    private fun buildTopTenDefaults(): List<String> {
        val merged = LinkedHashSet<String>(10)
        merged.addAll(recentEmojis)
        merged.addAll(defaultQuickEmojis)
        return merged.take(10)
    }

    /**
     * Order-independent multi-word prefix search:
     * Typing "heart blue" or "blue heart" matches any entry where EVERY query token
     * is a prefix of at least one keyword token.
     */
    fun searchEmojis(query: String): List<String> {
        val queryTokens =
            query
                .trim()
                .lowercase()
                .split(' ')
                .filter { it.isNotEmpty() }
        if (queryTokens.isEmpty()) return buildTopTenDefaults()

        val scored =
            catalog
                .asSequence()
                .mapNotNull { entry ->
                    // Every typed word must prefix-match at least one keyword token
                    val allMatch =
                        queryTokens.all { qTok ->
                            entry.tokens.any { kTok -> kTok.startsWith(qTok) }
                        }
                    if (!allMatch) return@mapNotNull null

                    // Score: exact token hits + earlier position in emoji name rank higher
                    var score = 0
                    for (qTok in queryTokens) {
                        val idx = entry.tokens.indexOfFirst { it.startsWith(qTok) }
                        if (idx >= 0) {
                            if (entry.tokens[idx] == qTok) score += 20
                            score += (10 - idx.coerceAtMost(9))
                        }
                    }
                    if (recentEmojis.contains(entry.glyph)) score += 15
                    entry.glyph to score
                }.sortedByDescending { it.second }
                .map { it.first }
                .take(10)
                .toList()

        return scored.ifEmpty { buildTopTenDefaults() }
    }
}
