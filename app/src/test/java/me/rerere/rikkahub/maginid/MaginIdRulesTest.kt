package me.rerere.rikkahub.maginid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaginIdRulesTest {
    @Test fun emailAddress() {
        assertEquals("m@example.org", MaginIdRules.normalize(" M@Example.org "))
        assertTrue(MaginIdRules.email("M@Example.org"))
        assertFalse(MaginIdRules.email("m @example.org"))
        assertFalse(MaginIdRules.email("m@example"))
    }

    @Test fun bcryptByteBoundary() {
        assertFalse(MaginIdRules.newPassword("a".repeat(11)))
        assertTrue(MaginIdRules.newPassword("a".repeat(12)))
        assertTrue(MaginIdRules.newPassword("é".repeat(36)))
        assertFalse(MaginIdRules.newPassword("é".repeat(37)))
        assertFalse(MaginIdRules.newPassword(" ".repeat(20)))
    }

    @Test fun proofAndSessionTypes() {
        assertTrue(MaginIdRules.code("01234567"))
        assertFalse(MaginIdRules.code("12345x"))
        assertTrue(MaginIdRules.session("mxs_" + "a".repeat(64)))
        assertFalse(MaginIdRules.session("ost_" + "a".repeat(64)))
        assertFalse(MaginIdRules.session("mxs_"))
    }
}
