package com.example.parcelfinder.domain.pickup

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTargetListTest {
    @Test fun normalizesRejectsDuplicatesAndInvalidCodes() {
        val (one, added) = SearchTargetList.add(emptyList(), " 2432 ")
        assertEquals(TargetAddResult.ADDED, added)
        assertEquals(SearchTarget("2432", "2432"), one.single())
        assertEquals(TargetAddResult.DUPLICATE, SearchTargetList.add(one, "2432").second)
        assertEquals(TargetAddResult.INVALID, SearchTargetList.add(one, "24A2").second)
        assertEquals(TargetAddResult.ADDED, SearchTargetList.add(one, "8-5-2432").second)
    }

    @Test fun enforcesTwentyTargetLimit() {
        val full = (1000 until 1020).map { SearchTarget(it.toString(), it.toString()) }
        assertEquals(TargetAddResult.LIMIT_REACHED, SearchTargetList.add(full, "9999").second)
        assertEquals(full, SearchTargetList.add(full, "9999").first)
    }
}
