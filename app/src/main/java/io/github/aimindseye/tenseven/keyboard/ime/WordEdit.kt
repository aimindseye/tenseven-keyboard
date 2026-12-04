package io.github.aimindseye.tenseven.keyboard.ime

/** Pure text helpers for gestures that edit by word. */
object WordEdit {
    private val SPACES = charArrayOf(' ', '\n', '\t')

    /**
     * How many characters to delete to remove the word before the cursor, given the text just before the cursor
     * ([before]). Trailing spaces go with the word ("hello world  " -> deletes "world  "). 0 if there is nothing to delete.
     */
    fun lengthOfWordBeforeCursor(before: String): Int {
        if (before.isEmpty()) return 0
        val trimmed = before.trimEnd(*SPACES)
        if (trimmed.isEmpty()) return before.length // only spaces: clear them
        val boundary = trimmed.lastIndexOfAny(SPACES)
        return before.length - (boundary + 1)
    }

    /**
     * The word typed just before the one being typed, for word-pair suggestions. [before] is the text before the
     * cursor and ends with [current] (the word being typed, maybe empty). Only a word separated by spaces counts:
     * after a full stop, comma, new line or other punctuation there is no previous word.
     */
    fun previousWord(
        before: String,
        current: String,
    ): String? {
        val head = if (before.endsWith(current)) before.substring(0, before.length - current.length) else ""
        val gap = head.length - head.trimEnd(' ', '\t').length
        if (gap == 0) return null
        val text = head.substring(0, head.length - gap)
        var start = text.length
        while (start > 0 && (text[start - 1].isLetter() || text[start - 1] == '\'')) start--
        return text.substring(start).trim('\'').takeIf { it.isNotEmpty() }
    }

    /** "i", "i'm", "i'll", "i've" and "i'd" with a capital I; null for any other word. */
    fun capitalI(word: String): String? = if (word in LOWER_I) "I" + word.substring(1) else null

    private val LOWER_I = setOf("i", "i'm", "i'll", "i've", "i'd", "i’m", "i’ll", "i’ve", "i’d")

    /**
     * True when typing [symbol] should first remove the space before the cursor: [before] (the two characters before
     * it) is a letter or digit then one space, as after picking a word, and [symbol] is . or , (or ! and ? unless
     * [frenchSpacing], where a space before them is correct).
     */
    fun dropsSpaceBefore(
        symbol: String,
        before: CharSequence?,
        frenchSpacing: Boolean,
    ): Boolean {
        val joins = symbol == "." || symbol == "," || (!frenchSpacing && (symbol == "!" || symbol == "?"))
        return joins && before != null && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()
    }
}
