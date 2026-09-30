package com.example.parcelfinder.ui.camera

import com.example.parcelfinder.R
import org.junit.Assert.assertEquals
import org.junit.Test

class MultiTargetStatusTextTest {
    @Test fun compactStatusShowsSearchingPartialAndAllFoundStates() {
        assertEquals(R.string.camera_searching_count, compactTargetStatusStringRes(0, 3))
        assertEquals(R.string.camera_found_count, compactTargetStatusStringRes(2, 3))
        assertEquals(R.string.camera_all_found, compactTargetStatusStringRes(3, 3))
    }
}
