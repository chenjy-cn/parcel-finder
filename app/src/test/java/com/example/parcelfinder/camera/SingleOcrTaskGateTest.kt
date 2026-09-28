package com.example.parcelfinder.camera

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleOcrTaskGateTest {
    @Test
    fun onlyOneTaskCanBeActiveUntilCompletion() {
        val gate = SingleOcrTaskGate()

        assertTrue(gate.tryBegin())
        assertTrue(gate.isBusy())
        assertFalse(gate.tryBegin())
        gate.end()
        assertTrue(gate.tryBegin())
    }
}
