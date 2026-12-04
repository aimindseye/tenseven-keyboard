package io.github.aimindseye.tenseven.keyboard.engine

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executor
import kotlin.math.min

/**
 * Offline word prediction. Pure Kotlin (no Android types) so it is unit tested on the JVM.
 *
 * - Words come from a [Lexicon]: [CORE_WORDS] at first, then the full word list once [setBase] installs it (the
 *   service parses it off the main thread). Lookups ignore case, apostrophes and hyphens, so "dont" offers "don't".
 * - Learned words and word pairs ("thank" then "you") are kept in memory and written only through [persist], on
 *   [writer], as atomic rewrites. Both are capped ([MAX_LEARNED], [MAX_PAIRS]) and erased by [clearLearned].
 * - A learned pair lifts the second word when the first was typed just before it, so the bar's first choice
 *   follows how you write without showing a bar between words.
 * - Typos: words one Titan 2 key away still match ([NEIGHBORS]); only words starting with the typed letter or a
 *   neighbouring one are scanned, so this stays cheap with tens of thousands of words.
 */
class PredictionEngine(
    private val userFile: File? = null,
    private val writer: Executor = Executor { it.run() },
    baseWords: List<String> = CORE_WORDS,
    private val pairFile: File? = userFile?.let { File(it.parentFile, PAIR_FILE_NAME) },
) {
    private var base: Lexicon = Lexicon.ofRanked(baseWords)
    private var keys: Array<String> = emptyArray()
    private var forms: Array<String> = emptyArray()
    private var freq: IntArray = IntArray(0)
    private val learned = LinkedHashMap<String, Int>()
    private val pairs = LinkedHashMap<String, Int>()
    private var dirty = false

    init {
        readCounts(userFile, learned) { isLearnable(it) }
        readCounts(pairFile, pairs) { key -> key.split(' ').let { it.size == 2 && it.all(::isLearnable) } }
        rebuild()
    }

    /** Installs the full word list, keeping everything learned. Call on the thread that uses the engine. */
    fun setBase(lexicon: Lexicon) {
        base = lexicon
        rebuild()
    }

    fun wordCount(): Int = keys.size

    fun learnedCount(): Int = learned.size

    /** Learns [rawWord]; with [previous] (the word typed just before it) also learns the pair. */
    fun learnWord(
        rawWord: String,
        previous: String? = null,
    ) {
        val clean = rawWord.trim().lowercase()
        if (!isLearnable(clean)) return
        bump(learned, clean, MAX_LEARNED)
        addOrBoost(clean, LEARN_WEIGHT)
        val prev = previous?.trim()?.lowercase()
        if (prev != null && isLearnable(prev)) bump(pairs, "${Lexicon.keyOf(prev)} ${Lexicon.keyOf(clean)}", MAX_PAIRS)
        dirty = true
    }

    fun clearLearned() {
        learned.clear()
        pairs.clear()
        dirty = false
        rebuild()
        userFile?.let { file -> writer.execute { runCatching { Files.deleteIfExists(file.toPath()) } } }
        pairFile?.let { file -> writer.execute { runCatching { Files.deleteIfExists(file.toPath()) } } }
    }

    /** Writes the learned words and pairs if they changed. Safe to call often; does the I/O on [writer]. */
    fun persist() {
        if (!dirty) return
        dirty = false
        val words = userFile?.let { it to snapshot(learned) }
        val pairSnapshot = pairFile?.let { it to snapshot(pairs) }
        writer.execute {
            words?.let { (file, text) -> writeAtomically(file, text) }
            pairSnapshot?.let { (file, text) -> writeAtomically(file, text) }
        }
    }

    /**
     * Up to 3 candidates for the BB10 bar: [Left (second best), Center (best), Right (third)].
     * Empty slots are "". [previous] is the word before the one being typed, if any.
     */
    fun predict(
        prefix: String,
        preserveCaseOf: String = prefix,
        previous: String? = null,
    ): List<String> {
        val query = Lexicon.keyOf(prefix.trim())
        if (query.isEmpty()) return emptyList()
        val prevKey = previous?.let { Lexicon.keyOf(it) }?.takeIf { it.isNotEmpty() }

        val top = ArrayList<Int>(TOP)
        var i = lowerBound(query)
        while (i < keys.size && keys[i].startsWith(query)) {
            insertTop(top, i, query, prevKey)
            i++
        }
        val picks = ArrayList<String>(TOP)
        top.forEach { idx -> if (picks.none { it.equals(forms[idx], ignoreCase = true) }) picks += forms[idx] }
        if (picks.size < SLOTS && query.length >= 2) picks += fuzzy(query, picks, SLOTS - picks.size)

        val cased = picks.take(SLOTS).map { applyCaseStyle(it, preserveCaseOf) }
        return when (cased.size) {
            0 -> emptyList()
            1 -> listOf("", cased[0], "")
            2 -> listOf(cased[1], cased[0], "")
            else -> listOf(cased[1], cased[0], cased[2])
        }
    }

    private fun fuzzy(
        query: String,
        exclude: List<String>,
        count: Int,
    ): List<String> {
        val found = ArrayList<Pair<String, Float>>()
        val starts = (NEIGHBORS[query[0]].orEmpty() + query[0]).toSet()
        for (start in starts) {
            var j = lowerBound(start.toString())
            while (j < keys.size && keys[j].isNotEmpty() && keys[j][0] == start) {
                fuzzyScore(query, j, exclude)?.let { found += forms[j] to it }
                j++
            }
        }
        return found
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.lowercase() }
            .take(count)
    }

    private fun fuzzyScore(
        query: String,
        index: Int,
        exclude: List<String>,
    ): Float? {
        val k = keys[index]
        if (k.length < query.length - 1) return null
        val dist = qwertyDistance(query, k)
        val excluded = exclude.any { it.equals(forms[index], ignoreCase = true) }
        return if (dist <= MAX_FUZZY && !excluded) freq[index] / (1f + dist * FUZZY_PENALTY) else null
    }

    private fun rebuild() {
        keys = base.keys.copyOf()
        forms = base.forms.copyOf()
        freq = base.freq.copyOf()
        learned.forEach { (w, c) -> addOrBoost(w, c * LEARN_WEIGHT) }
    }

    /** Adds [weight] to the entry for [word] (the same form, or the first form sharing its key), or inserts it. */
    private fun addOrBoost(
        word: String,
        weight: Int,
    ) {
        val key = Lexicon.keyOf(word)
        val at = lowerBound(key)
        var match = -1
        var j = at
        while (j < keys.size && keys[j] == key) {
            if (forms[j].equals(word, ignoreCase = true)) {
                match = j
                break
            }
            if (match < 0) match = j
            j++
        }
        if (match >= 0) {
            freq[match] += weight
            return
        }
        keys = insert(keys, at, key)
        forms = insert(forms, at, word)
        freq = freq.copyOfRange(0, at) + intArrayOf(weight) + freq.copyOfRange(at, freq.size)
    }

    private fun score(
        index: Int,
        query: String,
        prevKey: String?,
    ): Int {
        val exact = if (keys[index] == query) EXACT_BONUS else 0
        val pair = prevKey?.let { pairs["$it ${keys[index]}"] }?.let { it * PAIR_WEIGHT } ?: 0
        return freq[index] + exact + pair
    }

    private fun insertTop(
        top: MutableList<Int>,
        index: Int,
        query: String,
        prevKey: String?,
    ) {
        val s = score(index, query, prevKey)
        if (top.size == TOP && s <= score(top.last(), query, prevKey)) return
        var pos = top.size
        while (pos > 0 && score(top[pos - 1], query, prevKey) < s) pos--
        top.add(pos, index)
        if (top.size > TOP) top.removeAt(top.size - 1)
    }

    private fun lowerBound(query: String): Int {
        var lo = 0
        var hi = keys.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (keys[mid] < query) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /**
     * Typo distance between what was typed and the start of a word: an edit distance where a Titan 2 neighbouring
     * key costs less than any other wrong key, a missing or extra letter costs [GAP_COST] and two swapped letters
     * [SWAP_COST]. Compared against the word's first `a.length - 1` to `a.length + 1` letters, so a typo is forgiven
     * while the word is still being typed. Stops early once every path costs more than [MAX_FUZZY].
     */
    private fun qwertyDistance(
        a: String,
        b: String,
    ): Float {
        val cols = min(b.length, a.length + 1)
        var prev2 = FloatArray(cols + 1)
        var prev = FloatArray(cols + 1) { it * GAP_COST }
        var cur = FloatArray(cols + 1)
        for (i in 1..a.length) {
            cur[0] = i * GAP_COST
            var rowMin = cur[0]
            for (j in 1..cols) {
                val sub = prev[j - 1] + substitutionCost(a[i - 1], b[j - 1])
                var best = minOf(sub, prev[j] + GAP_COST, cur[j - 1] + GAP_COST)
                if (isSwap(a, b, i, j)) best = minOf(best, prev2[j - 2] + SWAP_COST)
                cur[j] = best
                rowMin = minOf(rowMin, best)
            }
            if (rowMin > MAX_FUZZY) return rowMin
            val recycled = prev2
            prev2 = prev
            prev = cur
            cur = recycled
        }
        var result = Float.MAX_VALUE
        for (j in maxOf(0, a.length - 1)..cols) result = minOf(result, prev[j])
        return result
    }

    private fun isSwap(
        a: String,
        b: String,
        i: Int,
        j: Int,
    ): Boolean = i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]

    private fun substitutionCost(
        x: Char,
        y: Char,
    ): Float =
        when {
            x == y -> 0f
            NEIGHBORS[x]?.contains(y) == true -> NEIGHBOR_COST
            else -> OTHER_COST
        }

    private fun applyCaseStyle(
        candidate: String,
        template: String,
    ): String =
        when {
            template.isEmpty() -> candidate
            template.length > 1 && template.all { !it.isLetter() || it.isUpperCase() } -> candidate.uppercase()
            template.first().isUpperCase() -> candidate.replaceFirstChar { it.uppercaseChar() }
            else -> candidate
        }

    companion object {
        const val MAX_LEARNED = 5000
        const val MAX_PAIRS = 5000
        const val PAIR_FILE_NAME = "user_pairs.tsv"
        private const val MAX_COUNT = 50
        private const val LEARN_WEIGHT = 30
        private const val PAIR_WEIGHT = 200
        private const val EXACT_BONUS = 500
        private const val MAX_FUZZY = 1.3f
        private const val FUZZY_PENALTY = 4f
        private const val GAP_COST = 0.8f
        private const val SWAP_COST = 0.6f
        private const val NEIGHBOR_COST = 0.45f
        private const val OTHER_COST = 1.0f
        private const val TOP = 5
        private const val SLOTS = 3
        private val LEARNABLE = Regex("^\\p{L}+(?:'\\p{L}+)?$")

        /** Letters, optionally with one inner apostrophe ("don't"), 2 to 32 characters. */
        fun isLearnable(w: String): Boolean = w.length in 2..32 && LEARNABLE.matches(w)

        private inline fun <reified T> insert(
            array: Array<T>,
            at: Int,
            value: T,
        ): Array<T> = array.copyOfRange(0, at) + value + array.copyOfRange(at, array.size)

        private fun bump(
            map: LinkedHashMap<String, Int>,
            key: String,
            cap: Int,
        ) {
            val count = min((map.remove(key) ?: 0) + 1, MAX_COUNT)
            map[key] = count
            while (map.size > cap) map.remove(map.keys.first())
        }

        private fun snapshot(m: Map<String, Int>): String = m.entries.joinToString("") { "${it.key}\t${it.value}\n" }

        private fun readCounts(
            file: File?,
            into: MutableMap<String, Int>,
            valid: (String) -> Boolean,
        ) {
            if (file == null || !file.exists()) return
            runCatching {
                file.forEachLine { line ->
                    val tab = line.lastIndexOf('\t')
                    val key = if (tab > 0) line.substring(0, tab) else line
                    if (!valid(key)) return@forEachLine
                    into[key] = line.substring(tab + 1).toIntOrNull()?.coerceIn(1, MAX_COUNT) ?: 1
                }
            }
        }

        /** Atomic replace: a crash mid-write leaves the old file, never a half-written one. */
        private fun writeAtomically(
            file: File,
            text: String,
        ) {
            runCatching {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(text)
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            }
        }

        private val NEIGHBORS =
            mapOf(
                'q' to "wa",
                'w' to "qeas",
                'e' to "wrsd",
                'r' to "etdf",
                't' to "ryfg",
                'y' to "tugh",
                'u' to "yihj",
                'i' to "uojk",
                'o' to "ipkl",
                'p' to "ol",
                'a' to "qwsz",
                's' to "awedxz",
                'd' to "serfcx",
                'f' to "drtgvc",
                'g' to "ftyhbv",
                'h' to "gyujnb",
                'j' to "huikmn",
                'k' to "jiolm",
                'l' to "kop",
                'z' to "asx",
                'x' to "zsdc",
                'c' to "xdfv",
                'v' to "cfgb",
                'b' to "vghn",
                'n' to "bhjm",
                'm' to "njk",
            )

        val CORE_WORDS: List<String> =
            (
                "the to and a of in is it you that for on with are as be this have from or one had by word but " +
                    "not what all were we when your can said there use an each which she do how their if will up " +
                    "other about out many then them these so some her would make like him into time has look two " +
                    "more write go see number no way could people my than first water been call who oil its now " +
                    "find long down day did get come made may part just know take good think also back after work " +
                    "well even want because any give most us here need right still should where let great same " +
                    "please thanks thank meeting tomorrow today tonight morning afternoon evening weekend message " +
                    "email check update working running building testing issue fixed ready done git commit push " +
                    "pull branch merge status diff log sudo grep ssh adb shell install build debug release kotlin " +
                    "android compose service function class object val var return import package private public " +
                    "override null true false string int boolean list map filter config server local"
            ).split(' ').distinct()
    }
}
