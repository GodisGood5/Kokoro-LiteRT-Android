package io.github.kazeevn.kokorotts.engine

import io.github.kazeevn.kokorotts.g2p.EnglishG2P
import io.github.kazeevn.kokorotts.g2p.TestSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChunkerTest {
    private val g2p = EnglishG2P(TestSupport.lexicon(false), false, null)
    private val limit = 98 // 256 frames / 2.6 per phoneme

    private fun chunks(text: String) =
        Chunker.chunks(text, g2p.phonemize(text).second, limit).map { c -> text.substring(c.first().start, c.last().end) }

    private fun assertWithinBudget(text: String) {
        for (c in Chunker.chunks(text, g2p.phonemize(text).second, limit)) assertTrue(Chunker.psOf(c).length <= limit)
    }

    @Test fun splitsAtTheComma() {
        val s = "She had always believed that the house at the end of the street was empty, " +
            "but tonight there was a light burning in the upstairs window."
        assertEquals(listOf(s.substringBefore(" but"), s.substringAfter(", ")), chunks(s))
    }

    @Test fun splitsNearTheMiddleWithoutPunctuation() {
        val s = "He walked slowly along the narrow path that wound between the old stone walls " +
            "of the village and the dark fields beyond them."
        val c = chunks(s)
        assertEquals(2, c.size)
        // at a clause-opening word, not "…fields | beyond them."
        assertTrue(c[1], c[1].split(" ").first() in setOf("that", "and"))
        assertWithinBudget(s)
    }

    @Test fun packsShortSentences() {
        val s = "It was late. The rain had stopped. Nobody spoke."
        assertEquals(listOf(s), chunks(s))
    }

    @Test fun keepsSentencesWholeWhenPacking() {
        val a = "The committee met on Tuesday to discuss the budget for the coming year."
        val b = "Nobody expected the meeting to last more than an hour."
        assertEquals(listOf(a, b), chunks("$a $b"))
    }

    @Test fun longSentenceInSeveralParts() {
        val s = "The old man who had lived in the cottage by the river for as long as anyone could remember " +
            "walked every morning to the market in the town where he bought bread and cheese and sometimes " +
            "a little fish for his cat which waited for him on the doorstep until he came back in the evening."
        val c = chunks(s)
        assertTrue(c.toString(), c.size in 3..4)
        // every part after the first opens a clause
        for (p in c.drop(1)) assertTrue(p, p.split(" ").first() in setOf("who", "as", "where", "which", "and", "until"))
        assertWithinBudget(s)
    }

    @Test fun prefersACommaFurtherOn() {
        val s = "However little known the feelings or views of such a man may be on his first entering a " +
            "neighbourhood, this truth is so well fixed in the minds of the surrounding families, that he is " +
            "considered the rightful property of some one or other of their daughters."
        val c = chunks(s)
        assertTrue(c.toString(), c.any { it.endsWith("neighbourhood,") } && c.any { it.endsWith("families,") })
        assertWithinBudget(s)
    }
}
