package io.github.aimindseye.tenseven.keyboard.engine

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Paint
import android.view.KeyEvent
import io.github.aimindseye.tenseven.keyboard.R
import java.util.concurrent.Executor

data class SymKeySpec(
    val keyCode: Int,
    val keyLabel: String,
    val symbol: String,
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

    private const val PREFS_FILE = "titankey_emoji"
    private const val KEY_USAGE = "emoji_usage"
    private const val KEY_LEGACY_RECENTS = "recent_emojis"
    private const val QUICK_SIZE = 10

    private var prefs: SharedPreferences? = null

    @Volatile
    private var index: EmojiIndex = EmojiIndex(emptyList())
    private var usage = EmojiUsage()

    /** Skin tone 0-5 applied to emoji that take one; set from the keyboard's settings. */
    var skinTone: Int = 0

    /** The quick row: your most used emoji, topped up with a few common ones. */
    val quickEmojis: List<String>
        get() = usage.top(QUICK_SIZE, defaultQuickEmojis.map { EmojiIndex.applyTone(it, toneFor(it)) })

    /**
     * Loads usage now and the emoji list on [loader] (parsing it and asking the font which emoji it can draw takes
     * longer than a key press should wait).
     */
    fun init(
        context: Context,
        loader: Executor,
    ) {
        if (prefs == null) {
            val p = context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            prefs = p
            usage = EmojiUsage(p.getString(KEY_USAGE, null))
            // Earlier versions kept the last 10 emoji; count each once so they stay in the quick row.
            p
                .getString(KEY_LEGACY_RECENTS, null)
                ?.split('\t')
                ?.reversed()
                ?.forEach { if (it.isNotBlank()) usage.record(it) }
            p
                .edit()
                .remove(KEY_LEGACY_RECENTS)
                .putString(KEY_USAGE, usage.serialize())
                .apply()
        }
        if (index.size > 0) return
        val res = context.applicationContext.resources
        loader.execute {
            val paint = Paint()
            val entries =
                runCatching {
                    res.openRawResource(R.raw.emoji_en).bufferedReader().useLines { EmojiIndex.parse(it) }
                }.getOrDefault(emptyList())
            // Leave out emoji newer than the phone's font, so the grid never shows empty boxes.
            val drawable =
                entries.map { e ->
                    if (paint.hasGlyph(e.glyph)) {
                        e.copy(toneable = e.toneable && paint.hasGlyph(EmojiIndex.applyTone(e.glyph, 1)))
                    } else {
                        null
                    }
                }
            index = EmojiIndex(drawable.filterNotNull())
        }
    }

    fun recordEmojiUsed(glyph: String) {
        usage.record(glyph)
        prefs?.edit()?.putString(KEY_USAGE, usage.serialize())?.apply()
    }

    fun searchEmojis(
        query: String,
        limit: Int = EmojiIndex.RESULTS,
    ): List<String> {
        if (EmojiIndex.tokenize(query).isEmpty()) return quickEmojis
        val found = index.search(query, skinTone, usage, limit)
        // The emoji sheet falls back to the quick row; the word bar (a smaller limit) shows nothing instead.
        return if (found.isEmpty() && limit >= EmojiIndex.RESULTS) quickEmojis else found
    }

    private fun toneFor(glyph: String): Int = if (glyph in TONEABLE_DEFAULTS) skinTone else 0

    private val TONEABLE_DEFAULTS = setOf("👍", "🙏")
}
