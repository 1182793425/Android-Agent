package com.agentlab.bex

import com.agentlab.bex.layer05_androidapi.screen.ScreenTargetPixels
import org.junit.Assert.*
import org.junit.Test

class ScreenTargetPixelsTest {
    @Test fun advertisingOutsideTargetDoesNotInvalidateClick() {
        assertTrue(ScreenTargetPixels.matches(100, 100, 70, 70, 8,
            { _, _ -> 0 }, { x, y -> if (x < 40 && y < 40) 0xffffff else 0 }))
    }
    @Test fun changedTargetRejectsClick() {
        assertFalse(ScreenTargetPixels.matches(100, 100, 70, 70, 8,
            { _, _ -> 0 }, { _, _ -> 0xffffff }))
    }
    @Test fun minorCompressionNoiseIsTolerated() {
        assertTrue(ScreenTargetPixels.matches(100, 100, 70, 70, 8,
            { _, _ -> 0x303030 }, { _, _ -> 0x353535 }))
    }
    @Test fun outOfBoundsTargetIsRejected() {
        assertFalse(ScreenTargetPixels.matches(100, 100, 100, 70, 8,
            { _, _ -> 0 }, { _, _ -> 0 }))
    }
}
