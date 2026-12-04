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
}
