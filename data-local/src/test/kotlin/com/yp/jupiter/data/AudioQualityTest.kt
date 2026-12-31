package com.yp.jupiter.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioQualityTest {
    @Test fun decodedPrecisionIsNotReportedForLossyFiles() {
        assertEquals("AAC", codecName("audio/mp4a-latm"))
        assertEquals("MP3", codecName("audio/mpeg"))
        assertNull(sourceDepth("AAC", 16))
        assertNull(sourceDepth("MP3", 32))
        assertNull(sourceDepth("OPUS", 24))
    }

    @Test fun onlyExplicitValidSourceDepthIsShown() {
        assertEquals(24, sourceDepth(codecName("audio/flac"), 24))
        assertEquals(16, sourceDepth(codecName("audio/raw"), 16))
        assertNull(sourceDepth("FLAC", null))
        assertNull(sourceDepth("PCM", 0))
    }
}
