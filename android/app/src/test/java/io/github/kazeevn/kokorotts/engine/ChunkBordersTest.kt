package io.github.kazeevn.kokorotts.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import kotlin.math.sin

class ChunkBordersTest {
    private val stats = ChunkStats(0, 0, 0, emptyMap())

    /** [lead] samples of silence, [voiced] of a 200 Hz tone, [trail] of silence; a word at the onset. */
    private fun chunk(lead: Int, voiced: Int, trail: Int, punct: Char?) = Chunk(
        FloatArray(lead + voiced + trail) { i -> if (i in lead until lead + voiced) 0.3f * sin(i * 0.05f) else 0f },
        listOf(WordMark(lead, 0, 4)), stats, punct,
    )

    @Test fun midClauseSplitKeepsAWordGap() {
        val a = ChunkBorders.trim(chunk(7200, 24000, 12000, null), first = true, prevPunct = null, last = false)
        assertEquals(7200, ChunkBorders.leadingSilence(a.audio))
        assertEquals(960, ChunkBorders.trailingSilence(a.audio))
        val b = ChunkBorders.trim(chunk(7200, 24000, 12000, '.'), first = false, prevPunct = null, last = true)
        assertEquals(480, ChunkBorders.leadingSilence(b.audio))
        assertEquals(12000, ChunkBorders.trailingSilence(b.audio))
        assertEquals(480, b.words[0].sample)
    }

    @Test fun commaSplitKeepsAPause() {
        val a = ChunkBorders.trim(chunk(7200, 24000, 12000, ','), first = true, prevPunct = null, last = false)
        assertEquals(6000, ChunkBorders.trailingSilence(a.audio))
        val b = ChunkBorders.trim(chunk(7200, 24000, 12000, null), first = false, prevPunct = ',', last = true)
        assertEquals(2400, ChunkBorders.leadingSilence(b.audio))
    }

    @Test fun sentenceSplitIsLeftAlone() {
        val a = chunk(7200, 24000, 12000, '.')
        assertSame(a, ChunkBorders.trim(a, first = true, prevPunct = null, last = false))
        val b = chunk(7200, 24000, 12000, null)
        assertSame(b, ChunkBorders.trim(b, first = false, prevPunct = '?', last = true))
    }

    @Test fun silentChunkIsLeftAlone() {
        val a = chunk(4800, 0, 0, null)
        assertSame(a, ChunkBorders.trim(a, first = false, prevPunct = null, last = false))
    }
}
