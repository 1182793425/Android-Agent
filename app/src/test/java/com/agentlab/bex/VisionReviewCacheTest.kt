package com.agentlab.bex

import com.agentlab.bex.layer06_common.model.*
import org.junit.Assert.*
import org.junit.Test

class VisionReviewCacheTest {
    @Test fun previewUsesUnmodifiedInputAndEvictsOldImages() {
        for (i in 0..8) VisionReviewCache.put("review-test-$i", VisionFrame("image/jpeg", "YQ==", "frame"))
        assertTrue(VisionReviewCache.images.value.size <= 8)
        assertFalse(VisionReviewCache.images.value.containsKey("review-test-0"))
        assertEquals("YQ==", VisionReviewCache.images.value["review-test-8"]!!.base64)
    }
    @Test fun cacheEnforcesCharacterBudgetAsWellAsCount() {
        val frame = VisionFrame("image/jpeg", "A".repeat(4_000_000), "frame")
        for (i in 0..2) VisionReviewCache.put("large-review-$i", frame)
        assertTrue(VisionReviewCache.images.value.values.sumOf { it.base64.length.toLong() } <= 8_000_000)
    }
}
