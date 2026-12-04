package io.github.aimindseye.tenseven.keyboard.engine

/** One emoji from `res/raw/emoji_en.tsv`. [toneable] means a skin tone goes right after its first code point. */
data class EmojiEntry(
    val glyph: String,
    val toneable: Boolean,
    val tokens: List<String>,
    val name: String = "",
)

/**
 * Emoji search, skin tones and usage ranking. Pure Kotlin so it is unit tested on the JVM; loading the list and
 * checking which emoji the phone's font can draw happen in [SymAndEmojiCatalog].
 */
class EmojiIndex(
    private val entries: List<EmojiEntry>,
) {
    val size: Int get() = entries.size

    /**
     * Order-independent multi-word prefix search: "heart blue" and "blue heart" both match an emoji whose search
     * words include a word starting with each typed word. Exact words and the emoji's own name rank first, then
     * how often you use it. Results carry [tone] where the emoji takes one.
     */
    fun search(
        query: String,
        tone: Int = 0,
        usage: EmojiUsage? = null,
        limit: Int = RESULTS,
    ): List<String> {
        val queryTokens = tokenize(query)
        if (queryTokens.isEmpty()) return emptyList()
        return entries
            .asSequence()
            .mapNotNull { entry -> score(entry, queryTokens, tone, usage)?.let { entry to it } }
            .sortedByDescending { it.second }
            .take(limit)
            .map { (entry, _) -> display(entry, tone) }
            .toList()
    }

    private fun score(
        entry: EmojiEntry,
        queryTokens: List<String>,
        tone: Int,
        usage: EmojiUsage?,
    ): Int? {
        var score = 0
        for (q in queryTokens) {
            val idx = entry.tokens.indexOfFirst { it.startsWith(q) }
            if (idx < 0) return null
            if (entry.tokens[idx] == q) score += EXACT_WORD
            score += POSITION_MAX - idx.coerceAtMost(POSITION_MAX - 1)
        }
        // "fire" is the fire emoji before the fire engine: the emoji named exactly that, then shorter names.
        if (entry.name == queryTokens.joinToString(" ")) score += EXACT_NAME
        score -= entry.name.count { it == ' ' }
        val used = usage?.count(display(entry, tone)) ?: 0
        return score + minOf(used, USAGE_CAP) * USAGE_WEIGHT
    }

    private fun display(
        entry: EmojiEntry,
        tone: Int,
    ): String = if (entry.toneable) applyTone(entry.glyph, tone) else entry.glyph

    companion object {
        const val RESULTS = 10
        private const val EXACT_WORD = 20
        private const val EXACT_NAME = 30
        private const val POSITION_MAX = 10
        private const val USAGE_WEIGHT = 3
        private const val USAGE_CAP = 10
        private const val VS16 = '️'
        private const val FIRST_TONE = 0x1F3FB
        private const val COLUMNS = 4
        private const val COL_SEARCH = 3

        /** Skin tones 1 (light) to 5 (dark); 0 is the default yellow. */
        const val TONES = 5

        fun tokenize(query: String): List<String> =
            query
                .trim()
                .lowercase()
                .split(' ')
                .filter { it.isNotEmpty() }

        /** [glyph] with skin [tone] (1-5) inserted after its first code point; [glyph] itself for tone 0. */
        fun applyTone(
            glyph: String,
            tone: Int,
        ): String {
            if (tone !in 1..TONES || glyph.isEmpty()) return glyph
            val firstLen = Character.charCount(glyph.codePointAt(0))
            var rest = glyph.substring(firstLen)
            if (rest.startsWith(VS16)) rest = rest.substring(1)
            val modifier = String(Character.toChars(FIRST_TONE + tone - 1))
            return glyph.substring(0, firstLen) + modifier + rest
        }

        /** Parses `emoji<TAB>tone<TAB>name<TAB>search words` lines; malformed lines are skipped. */
        fun parse(lines: Sequence<String>): List<EmojiEntry> =
            lines
                .mapNotNull { line ->
                    val cols = line.split('\t')
                    val tokens = if (cols.size == COLUMNS) tokenize(cols[COL_SEARCH]) else emptyList()
                    if (tokens.isEmpty() || cols[0].isBlank()) return@mapNotNull null
                    EmojiEntry(glyph = cols[0], toneable = cols[1] == "1", tokens = tokens, name = cols[2].lowercase())
                }.toList()
    }
}

/**
 * How often each emoji is used, for the quick row and search ranking. Counts halve when they grow large, so what
 * you use now outranks what you used months ago. Serialised as `emoji<TAB>count` lines.
 */
class EmojiUsage(
    serialized: String? = null,
) {
    private val counts = LinkedHashMap<String, Int>()

    init {
        serialized?.lineSequence()?.forEach { line ->
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) return@forEach
            val n = line.substring(tab + 1).toIntOrNull() ?: return@forEach
            if (n > 0) counts[line.substring(0, tab)] = n
        }
    }

    fun count(glyph: String): Int = counts[glyph] ?: 0

    fun record(glyph: String) {
        if (glyph.isBlank()) return
        val n = (counts.remove(glyph) ?: 0) + 1
        counts[glyph] = n
        if (n > DECAY_AT) {
            counts.replaceAll { _, c -> c / 2 }
            counts.values.removeAll { it == 0 }
        }
        while (counts.size > MAX_TRACKED) counts.remove(counts.keys.first())
    }

    /** Most used first; ties go to the most recently used. Topped up from [defaults] to [size]. */
    fun top(
        size: Int,
        defaults: List<String>,
    ): List<String> {
        val recency = counts.keys.withIndex().associate { it.value to it.index }
        val ranked = counts.keys.sortedWith(compareByDescending<String> { counts[it] }.thenByDescending { recency[it] })
        return (ranked + defaults).distinct().take(size)
    }

    fun serialize(): String = counts.entries.joinToString("\n") { "${it.key}\t${it.value}" }

    companion object {
        const val MAX_TRACKED = 60
        private const val DECAY_AT = 100
    }
}
