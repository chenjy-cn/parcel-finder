package com.example.parcelfinder.camera

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolutionResultEpochTest {
    @Test
    fun oldFrameResultIsRejectedAfterResolutionRebind() {
        val epoch = ResolutionResultEpoch()
        val oldFrame = epoch.current()
        assertTrue(epoch.isCurrent(oldFrame))

        epoch.invalidate()

        assertFalse(epoch.isCurrent(oldFrame))
        assertTrue(epoch.isCurrent(epoch.current()))
    }
}
