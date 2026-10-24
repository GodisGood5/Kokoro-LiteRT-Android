package io.github.kazeevn.kokorotts.engine

/**
 * Pauses where a request is split into chunks. Each chunk is synthesized as an utterance of its
 * own, with ~0.3–0.7 s of silence after it and ~0.3 s before it, so a sentence split in two got a
 * ~0.8–1 s pause at the split, where the sentence synthesized whole has a comma's ~0.3–0.5 s or
 * none at all. The silence on both sides is cut down to roughly what the whole sentence would
 * have; splits after a sentence end keep Kokoro's own pause.
 */
internal object ChunkBorders {
    private const val WINDOW = 240 // 10 ms RMS windows
    private const val FLOOR = 1e-3 // -60 dBFS: Kokoro's silence is all but digital zero
    private const val FADE = 120 // 5 ms ramps at the cuts

    private fun ms(v: Int) = v * 24

    /** Silence kept (end of the earlier chunk, start of the later one) at a split after [punct]; null keeps all. */
    private fun keep(punct: Char?): Pair<Int, Int>? = when {
        punct != null && punct in Chunker.SENTENCE -> null
        punct != null && punct in Chunker.CLAUSE -> ms(250) to ms(100)
        else -> ms(40) to ms(20)
    }

    /**
     * [chunk] with its leading silence trimmed unless it is the request's [first] (the previous
     * chunk ended with [prevPunct]), and its trailing silence trimmed unless it is the [last].
     */
    fun trim(chunk: Chunk, first: Boolean, prevPunct: Char?, last: Boolean): Chunk {
        val a = chunk.audio
        val head = if (first) 0 else keep(prevPunct)?.let { (_, k) -> maxOf(0, leadingSilence(a) - k) } ?: 0
        val tail = if (last) 0 else keep(chunk.endPunct)?.let { (k, _) -> maxOf(0, trailingSilence(a) - k) } ?: 0
        if (head + tail == 0 || head + tail >= a.size) return chunk
        val out = a.copyOfRange(head, a.size - tail)
        val n = minOf(FADE, out.size / 2)
        for (i in 0 until n) {
            val g = i.toFloat() / n
            if (head > 0) out[i] *= g
            if (tail > 0) out[out.size - 1 - i] *= g
        }
        val words = if (head == 0) chunk.words else chunk.words.map { WordMark(maxOf(0, it.sample - head), it.start, it.end) }
        return Chunk(out, words, chunk.stats, chunk.endPunct)
    }

    private fun loud(a: FloatArray, w: Int): Boolean {
        var s = 0.0
        val end = minOf(a.size, (w + 1) * WINDOW)
        for (i in w * WINDOW until end) s += a[i] * a[i]
        return s / (end - w * WINDOW) > FLOOR * FLOOR
    }

    private fun windows(a: FloatArray) = (a.size + WINDOW - 1) / WINDOW

    /** Samples before the first window above the floor (all of them if none is). */
    fun leadingSilence(a: FloatArray): Int =
        (0 until windows(a)).firstOrNull { loud(a, it) }?.let { it * WINDOW } ?: a.size

    /** Samples after the last window above the floor (all of them if none is). */
    fun trailingSilence(a: FloatArray): Int =
        (windows(a) - 1 downTo 0).firstOrNull { loud(a, it) }?.let { maxOf(0, a.size - (it + 1) * WINDOW) } ?: a.size
}
