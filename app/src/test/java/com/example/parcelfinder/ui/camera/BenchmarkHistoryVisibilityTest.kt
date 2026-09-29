package com.example.parcelfinder.ui.camera

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkHistoryVisibilityTest {
    @Test fun releaseBuildCannotShowBenchmarkOrHistoryControls() {
        assertFalse(benchmarkToolsVisible(debuggable = false))
        assertTrue(benchmarkToolsVisible(debuggable = true))
    }
}
