package io.github.kazeevn.kokorotts.g2p

import org.junit.Assert.assertEquals
import org.junit.Test

/** A trailing "." makes some words abbreviations, but only where the context says so. */
class AbbreviationTest {
    private val g2p = EnglishG2P(TestSupport.lexicon(false), false, null)

    private fun ps(text: String) = g2p.phonemize(text).first

    @Test
    fun noIsNumberOnlyBeforeOne() {
        // Readest sends one sentence at a time, so a sentence-final "No." ends the input.
        assertEquals("nˈO.", ps("No."))
        assertEquals("ˈO nˈO.", ps("Oh no."))
        assertEquals("hˌi sˈɛd nˈO.", ps("He said no."))
        assertEquals("nˈʌmbəɹ fˈIv ɪz hˈɪɹ.", ps("No. 5 is here."))
        assertEquals("ɹˈum nˈʌmbəɹ twˈɛlv, plˈiz.", ps("Room No. 12, please."))
    }
}
