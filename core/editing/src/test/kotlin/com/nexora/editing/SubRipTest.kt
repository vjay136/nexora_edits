package com.nexora.editing

import kotlin.test.*
class SubRipTest {
    @Test fun preservesMultilineUnicodeAndTiming(){
        val cues=listOf(Subtitle(650,1520,"Hello\nनमस्ते"),Subtitle(2000,3600001,"Second"))
        assertEquals(cues,SubRip.read("\uFEFF"+SubRip.write(cues).replace("\n","\r\n")))
        assertFails {SubRip.read("1\n00:61:00,000 --> 00:62:00,000\nInvalid")}
    }
}
