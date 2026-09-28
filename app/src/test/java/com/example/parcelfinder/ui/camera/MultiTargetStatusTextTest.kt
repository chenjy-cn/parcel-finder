package com.example.parcelfinder.ui.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class MultiTargetStatusTextTest {
    @Test fun showsPartialAndAllFoundStates() {
        assertEquals("已找到：2 / 3 · 寻找中：1", multiTargetStatusText(2, 3))
        assertEquals("✅ 已找到全部 3 个目标", multiTargetStatusText(3, 3))
    }
}
