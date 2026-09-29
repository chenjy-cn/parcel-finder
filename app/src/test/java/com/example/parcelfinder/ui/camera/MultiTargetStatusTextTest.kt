package com.example.parcelfinder.ui.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class MultiTargetStatusTextTest {
    @Test fun compactStatusShowsSearchingPartialAndAllFoundStates() {
        assertEquals("正在寻找 3 个目标", compactTargetStatusText(0, 3))
        assertEquals("✅ 已找到 2 / 3", compactTargetStatusText(2, 3))
        assertEquals("✅ 已找到 3 / 3", compactTargetStatusText(3, 3))
    }
}
