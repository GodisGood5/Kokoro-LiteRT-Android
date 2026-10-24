package io.github.kazeevn.kokorotts.engine

import io.github.kazeevn.kokorotts.g2p.G2PToken

/**
 * Groups G2P tokens into chunks of at most a phoneme budget: whole sentences where they fit
 * (several to a chunk), longer sentences in near-equal parts split where a pause is natural.
 * Kokoro's KPipeline cuts at the last such place that fits instead, which with this app's small
 * budget (the 256-frame decoder) left tails like "…beyond them." as utterances of their own.
 */
internal object Chunker {
    const val SENTENCE = ".!?…"
    const val CLAUSE = ",;:—"
    /** Closing quotes and brackets: "…,”" ends with the comma. */
    val CLOSING = setOf(")", "”", "\"", "»")
    /** Words that open a clause: the next best place to split after punctuation. */
    private val CONJUNCTIONS = setOf(
        "and", "but", "or", "nor", "yet", "so", "that", "which", "who", "whom", "whose", "where", "when",
        "while", "because", "although", "though", "if", "unless", "until", "since", "as", "after", "before",
    )

    fun psOf(tks: List<G2PToken>) = tks.joinToString("") { it.phonemes + if (it.whitespace.isNotEmpty()) " " else "" }.trim()

    private fun isPunct(t: G2PToken, marks: String) = t.phonemes.length == 1 && t.phonemes[0] in marks

    /** The punctuation mark [tks] ends with, closing quotes and brackets aside. */
    fun endPunct(tks: List<G2PToken>): Char? =
        tks.lastOrNull { it.phonemes.isNotBlank() && it.phonemes !in CLOSING }?.phonemes?.singleOrNull()?.takeUnless(Char::isLetter)

    /** Chunks of [tokens] (from [text]) of at most [limit] phonemes, except single overlong words. */
    fun chunks(text: String, tokens: List<G2PToken>, limit: Int): List<List<G2PToken>> {
        val out = ArrayList<List<G2PToken>>()
        var cur = ArrayList<G2PToken>()
        for (s in sentences(tokens)) {
            if (psOf(cur + s).length <= limit) { cur.addAll(s); continue }
            if (cur.isNotEmpty()) out.add(cur)
            cur = ArrayList()
            if (psOf(s).length <= limit) cur.addAll(s) else out.addAll(split(text, s, limit))
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out.filter { psOf(it).isNotEmpty() }
    }

    private fun sentences(tokens: List<G2PToken>): List<List<G2PToken>> {
        val out = ArrayList<List<G2PToken>>()
        var start = 0
        var i = 0
        while (i < tokens.size) {
            if (isPunct(tokens[i++], SENTENCE)) {
                while (i < tokens.size && tokens[i].phonemes in CLOSING) i++
                out.add(tokens.subList(start, i))
                start = i
            }
        }
        if (start < tokens.size) out.add(tokens.subList(start, tokens.size))
        return out
    }

    /**
     * Splits an overlong sentence [tks] where it costs least: each split by where it falls
     * ([splitCost]), each part by how far its length is from the mean, each extra part by
     * [EXTRA_PART]. Parts start with a word. Exhaustive over splits before words (a sentence has
     * at most a few dozen), for the fewest possible parts up to two more.
     */
    private fun split(text: String, tks: List<G2PToken>, limit: Int): List<List<G2PToken>> {
        val total = psOf(tks).length
        // split points: before a word, plus both ends
        val at = listOf(0) + (1 until tks.size).filter { tks[it].phonemes.any(Char::isLetter) } + tks.size
        val len = Array(at.size) { i -> IntArray(at.size) { j -> if (j > i) psOf(tks.subList(at[i], at[j])).length else 0 } }
        val cut = DoubleArray(at.size) { i -> if (i == 0 || i == at.lastIndex) 0.0 else splitCost(text, tks, at[i]) }
        val kMin = (total + limit - 1) / limit
        var best: Pair<Double, List<Int>>? = null
        for (k in kMin..kMin + 2) {
            val mean = total.toDouble() / k
            // cost[m][j]: tks before at[j] in m parts; from[m][j]: where the last of them starts
            val cost = Array(k + 1) { DoubleArray(at.size) { Double.POSITIVE_INFINITY } }
            val from = Array(k + 1) { IntArray(at.size) }
            cost[0][0] = 0.0
            for (m in 1..k) for (j in 1 until at.size) for (i in 0 until j) {
                if (cost[m - 1][i].isInfinite() || len[i][j] > limit) continue
                val c = cost[m - 1][i] + cut[i] + BALANCE * ((len[i][j] - mean) / mean).let { it * it }
                if (c < cost[m][j]) { cost[m][j] = c; from[m][j] = i }
            }
            val c = cost[k][at.lastIndex] + EXTRA_PART * (k - kMin)
            if (c >= (best?.first ?: Double.POSITIVE_INFINITY)) continue
            val ends = ArrayList<Int>()
            var j = at.lastIndex
            for (m in k downTo 1) { ends.add(j); j = from[m][j] }
            best = c to ends.reversed()
        }
        // no split fits (a single overlong word): synthesizeChunk splits by frames instead
        val ends = best?.second ?: return listOf(tks)
        return ends.indices.map { p -> tks.subList(if (p == 0) 0 else at[ends[p - 1]], at[ends[p]]) }
    }

    private const val BALANCE = 4.0
    private const val EXTRA_PART = 1.0

    /** Cost of a split before token [z]: after a clause mark, before a conjunction, mid-clause. */
    private fun splitCost(text: String, tks: List<G2PToken>, z: Int): Double = when {
        tks.subList(0, z).lastOrNull { it.phonemes !in CLOSING }?.let { isPunct(it, CLAUSE) } == true -> 0.0
        text.substring(tks[z].start, tks[z].end).lowercase() in CONJUNCTIONS -> 2.0
        else -> 5.0
    }
}
