package io.github.aimindseye.tenseven.keyboard.engine

import java.text.Normalizer

/**
 * An immutable word list, sorted by [key] so a typed prefix is a binary-searched range.
 *
 * Each entry has a lookup key (lower case, apostrophes, hyphens and accents removed) and the form to type, so
 * "dont" finds "don't", "im" finds "I'm", "i" finds "I" and "senor" finds "señor". Several forms can share a key
 * ("well" and "we'll"); they are ordered by frequency within it.
 */
class Lexicon private constructor(
    internal val keys: Array<String>,
    internal val forms: Array<String>,
    internal val freq: IntArray,
) {
    val size: Int get() = keys.size

    companion object {
        /** Frequencies in word lists run 1-255; scaled so they sit well above a few learned uses. */
        const val FREQ_SCALE = 10
        private const val MAX_FREQ = 255

        val EMPTY = Lexicon(emptyArray(), emptyArray(), IntArray(0))

        /** The lookup key for [word]: lower case, without apostrophes, hyphens or accents ("Señor" is "senor"). */
        fun keyOf(word: String): String {
            val sb = StringBuilder(word.length)
            for (ch in word) {
                when {
                    ch == '\'' || ch == '’' || ch == '-' -> Unit
                    ch.code < ASCII_END -> sb.append(ch.lowercaseChar())
                    else -> sb.append(fold(ch.lowercaseChar()))
                }
            }
            return sb.toString()
        }

        /** [ch] without its accent: "é" is "e", "ß" is "ss". Letters with no plain form are kept. */
        private fun fold(ch: Char): String =
            LIGATURES[ch] ?: Normalizer
                .normalize(ch.toString(), Normalizer.Form.NFD)
                .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
                .ifEmpty { ch.toString() }

        private const val ASCII_END = 0x80
        private val LIGATURES = mapOf('ß' to "ss", 'œ' to "oe", 'æ' to "ae", 'ø' to "o", 'ł' to "l", 'đ' to "d")

        /** A lexicon from (form, frequency) pairs, frequency already scaled. Repeats of a form are dropped. */
        fun of(entries: Iterable<Pair<String, Int>>): Lexicon {
            val seen = HashSet<String>()
            val list = entries.filter { (form, _) -> form.isNotBlank() && seen.add(form) }
            val sorted =
                list
                    .map { (form, f) -> Triple(keyOf(form), form, f) }
                    .filter { it.first.isNotEmpty() }
                    .sortedWith(compareBy<Triple<String, String, Int>> { it.first }.thenByDescending { it.third })
            return Lexicon(
                Array(sorted.size) { sorted[it].first },
                Array(sorted.size) { sorted[it].second },
                IntArray(sorted.size) { sorted[it].third },
            )
        }

        /** A lexicon from a list in frequency order (most common first), as the built-in fallback words are. */
        fun ofRanked(words: List<String>): Lexicon = of(words.mapIndexed { i, w -> w to (words.size - i) * FREQ_SCALE })

        /**
         * Parses `res/raw/words_*.tsv` lines: `form<TAB>frequency` (1-255). Malformed lines are skipped.
         * [extra] words (in frequency order) are added with a modest frequency when the list lacks them.
         */
        fun parse(
            lines: Sequence<String>,
            extra: List<String> = emptyList(),
            extraFreq: Int = DEFAULT_EXTRA_FREQ,
        ): Lexicon {
            val entries = ArrayList<Pair<String, Int>>()
            val forms = HashSet<String>()
            for (line in lines) {
                val tab = line.indexOf('\t')
                val form = if (tab > 0) line.substring(0, tab) else ""
                val f = if (tab > 0) line.substring(tab + 1).trim().toIntOrNull() ?: 0 else 0
                if (f in 1..MAX_FREQ && forms.add(form)) entries += form to f * FREQ_SCALE
            }
            val keys = forms.mapTo(HashSet()) { keyOf(it) }
            for (w in extra) {
                if (keys.add(keyOf(w)) && forms.add(w)) entries += w to extraFreq * FREQ_SCALE
            }
            return of(entries)
        }

        private const val DEFAULT_EXTRA_FREQ = 120
    }
}
