package me.rerere.rikkahub

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageBudgetTest {
    @Test fun cacheScalesWithSmallHeapsAndCapsLargeOnes() {
        val mb = 1024L * 1024
        assertEquals(12 * mb, imageCacheBudget(96 * mb))
        assertEquals(24 * mb, imageCacheBudget(192 * mb))
        assertEquals(32 * mb, imageCacheBudget(512 * mb))
    }
}
