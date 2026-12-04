package io.github.aimindseye.tenseven.keyboard.engine

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.min

/**
 * Offline word prediction. Pure Kotlin (no Android types) so it is unit tested on the JVM.
 *
 * - Words live in a sorted array, so a prefix is a binary-searched range instead of a scan of the whole dictionary.
 * - Learned words are kept in memory and written to [userFile] only through [persist] (call it when the input
 *   session ends), on [writer], as one atomic rewrite. The prototype appended to the file on the UI thread on
 *   every word, which grew without bound and could stall typing.
 * - The learned list is capped at [MAX_LEARNED] and can be erased with [clearLearned].
 */
class PredictionEngine(
    private val userFile: File? = null,
    private val writer: Executor = Executor { it.run() },
    baseWords: List<String> = CORE_WORDS,
) {
    private var words: Array<String> = emptyArray()
    private var freq: IntArray = IntArray(0)
    private val learned = LinkedHashMap<String, Int>()
    private var dirty = false

    init {
        val merged = HashMap<String, Int>(baseWords.size * 2)
        baseWords.forEachIndexed { i, w -> merged[w] = (baseWords.size - i) * 10 }
        userFile?.takeIf { it.exists() }?.let { file ->
            runCatching {
                file.forEachLine { line ->
                    val parts = line.split('\t')
                    val w = parts.getOrNull(0)?.takeIf(::isLearnable) ?: return@forEachLine
                    val c = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, MAX_COUNT) ?: 1
                    learned[w] = c
                }
            }
        }
        learned.forEach { (w, c) -> merged[w] = (merged[w] ?: 0) + c * LEARN_WEIGHT }
        rebuild(merged)
    }

    private fun rebuild(merged: Map<String, Int>) {
        val sorted = merged.keys.sorted()
        words = sorted.toTypedArray()
        freq = IntArray(words.size) { merged.getValue(words[it]) }
    }

    fun learnedCount(): Int = learned.size

    fun learnWord(rawWord: String) {
        val clean = rawWord.trim().lowercase()
        if (!isLearnable(clean)) return
        val count = min((learned[clean] ?: 0) + 1, MAX_COUNT)
        learned.remove(clean)
        learned[clean] = count
        while (learned.size > MAX_LEARNED) {
            learned.remove(learned.keys.first())
        }
        val idx = words.binarySearch(clean)
        if (idx >= 0) {
            freq[idx] += LEARN_WEIGHT
        } else {
            val at = -idx - 1
            words = words.copyOfRange(0, at) + clean + words.copyOfRange(at, words.size)
            freq = freq.copyOfRange(0, at) + intArrayOf(LEARN_WEIGHT) + freq.copyOfRange(at, freq.size)
        }
        dirty = true
    }

    fun clearLearned() {
        learned.clear()
        dirty = false
        val merged = HashMap<String, Int>()
        CORE_WORDS.forEachIndexed { i, w -> merged[w] = (CORE_WORDS.size - i) * 10 }
        rebuild(merged)
        val file = userFile ?: return
        writer.execute { runCatching { file.delete() } }
    }

    /** Writes the learned words if they changed. Safe to call often; does the I/O on [writer]. */
    fun persist() {
        val file = userFile ?: return
        if (!dirty) return
        dirty = false
        val snapshot = learned.entries.joinToString("\n") { "${it.key}\t${it.value}" }
        writer.execute {
            runCatching {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(snapshot + "\n")
                // Atomic replace: a crash mid-write leaves the old file, never a half-written one.
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            }
        }
    }

    /**
     * Up to 3 candidates for the BB10 bar: [Left (second best), Center (best), Right (third)].
     * Empty slots are "".
     */
    fun predict(
        prefix: String,
        preserveCaseOf: String = prefix,
    ): List<String> {
        val query = prefix.trim().lowercase()
        if (query.isEmpty()) return emptyList()

        val top = ArrayList<Int>(TOP)
        val lo = lowerBound(query)
        var i = lo
        while (i < words.size && words[i].startsWith(query)) {
            insertTop(top, i, query)
            i++
        }
        val picks = top.map { words[it] }.toMutableList()

        if (picks.size < 3 && query.length >= 2) {
            val fuzzy = ArrayList<Pair<String, Float>>()
            for (j in words.indices) {
                val w = words[j]
                if (w.length !in (query.length - 1)..(query.length + 2) || w in picks) continue
                val dist = qwertyDistance(query, w)
                if (dist <= MAX_FUZZY) fuzzy += w to freq[j] / (1f + dist * 4f)
            }
            fuzzy.sortByDescending { it.second }
            fuzzy.take(3 - picks.size).forEach { picks += it.first }
        }

        val cased = picks.distinct().take(3).map { applyCaseStyle(it, preserveCaseOf) }
        return when (cased.size) {
            0 -> emptyList()
            1 -> listOf("", cased[0], "")
            2 -> listOf(cased[1], cased[0], "")
            else -> listOf(cased[1], cased[0], cased[2])
        }
    }

    private fun score(
        index: Int,
        query: String,
    ): Int = freq[index] + if (words[index] == query) EXACT_BONUS else 0

    private fun insertTop(
        top: MutableList<Int>,
        index: Int,
        query: String,
    ) {
        val s = score(index, query)
        if (top.size == TOP && s <= score(top.last(), query)) return
        var pos = top.size
        while (pos > 0 && score(top[pos - 1], query) < s) pos--
        top.add(pos, index)
        if (top.size > TOP) top.removeAt(top.size - 1)
    }

    private fun lowerBound(query: String): Int {
        var lo = 0
        var hi = words.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (words[mid] < query) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun qwertyDistance(
        a: String,
        b: String,
    ): Float {
        val len = min(a.length, b.length)
        var cost = abs(a.length - b.length) * 0.8f
        for (i in 0 until len) {
            if (a[i] != b[i]) {
                cost += if (NEIGHBORS[a[i]]?.contains(b[i]) == true) 0.45f else 1.0f
                if (cost > 1.3f) return cost
            }
        }
        return cost
    }

    private fun applyCaseStyle(
        candidate: String,
        template: String,
    ): String =
        when {
            template.isEmpty() -> candidate
            template.length > 1 && template.all { it.isUpperCase() } -> candidate.uppercase()
            template.first().isUpperCase() -> candidate.replaceFirstChar { it.uppercaseChar() }
            else -> candidate
        }

    companion object {
        const val MAX_LEARNED = 5000
        private const val MAX_COUNT = 50
        private const val LEARN_WEIGHT = 30
        private const val EXACT_BONUS = 500
        private const val MAX_FUZZY = 1.2f
        private const val TOP = 5

        fun isLearnable(w: String): Boolean = w.length in 2..32 && w.all { it.isLetter() }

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
