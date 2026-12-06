package com.project.vortex.callsagent.common.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneNormalizerTest {
    @Test
    fun `local mobile gets the Panama prefix`() {
        assertEquals("50761234567", PhoneNormalizer.normalize("6123-4567"))
    }

    @Test
    fun `international numbers keep their digits`() {
        assertEquals("50761234567", PhoneNormalizer.normalize("+507 6123 4567"))
        assertEquals("15551234567", PhoneNormalizer.normalize("+1 (555) 123-4567"))
    }
}
