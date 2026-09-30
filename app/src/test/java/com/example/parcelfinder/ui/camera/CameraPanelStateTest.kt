package com.example.parcelfinder.ui.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraPanelStateTest {
    @Test fun startsWithNoExpandedPanel() {
        assertEquals(CameraPanelState.Panel.NONE, CameraPanelState().current)
    }

    @Test fun targetListAndDebugAreMutuallyExclusive() {
        val panels = CameraPanelState()
        panels.toggleDebug()
        assertEquals(CameraPanelState.Panel.DEBUG, panels.current)
        panels.openTargets()
        assertEquals(CameraPanelState.Panel.TARGETS, panels.current)
        panels.closeTargets()
        assertEquals(CameraPanelState.Panel.NONE, panels.current)
    }

    @Test fun staleCloseCannotDismissAnotherPanel() {
        val panels = CameraPanelState()
        panels.openTargets()
        panels.toggleDebug()
        panels.closeTargets()
        assertEquals(CameraPanelState.Panel.DEBUG, panels.current)
        panels.closeDebug()
        assertEquals(CameraPanelState.Panel.NONE, panels.current)
    }
}
