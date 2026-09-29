package com.example.parcelfinder.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BenchmarkStatisticsTest {
    @Test
    fun calculatesOddSampleStatistics() {
        val result = BenchmarkStatistics.from(listOf(50L, 20L, 30L))!!

        assertEquals(30.0, result.median, 0.001)
        assertEquals(33.333, result.average, 0.001)
        assertEquals(20L, result.min)
        assertEquals(50L, result.max)
        assertEquals(50L, result.p90)
    }

    @Test
    fun calculatesEvenSampleMedianWithoutOverflow() {
        val result = BenchmarkStatistics.from(listOf(Long.MAX_VALUE, Long.MAX_VALUE - 2))!!

        assertEquals(Long.MAX_VALUE.toDouble(), result.median, 1.0)
    }

    @Test
    fun emptyWindowHasNoStatistics() {
        assertNull(BenchmarkStatistics.from(emptyList()))
    }
}
