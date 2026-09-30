package com.example.parcelfinder.ui.photo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSearchRequestGateTest {
    @Test fun oldOcrResultCannotOverwriteNewPhoto() {
        val gate = PhotoSearchRequestGate()
        val oldRequest = gate.begin()
        val newRequest = gate.begin()
        assertFalse(gate.isCurrent(oldRequest))
        assertTrue(gate.isCurrent(newRequest))
    }

    @Test fun leavingPhotoScreenRejectsLateResult() {
        val gate = PhotoSearchRequestGate()
        val request = gate.begin()
        gate.invalidate()
        assertFalse(gate.isCurrent(request))
    }

    @Test fun staleChinesePassAfterNewScreenshotCannotReplaceReview() {
        val gate = PhotoSearchRequestGate()
        val oldRequest = gate.begin()
        var visibleReview = "new screenshot"
        val lateChineseCallback = {
            if (gate.isCurrent(oldRequest)) visibleReview = "old Chinese OCR"
        }
        gate.begin()
        lateChineseCallback()
        org.junit.Assert.assertEquals("new screenshot", visibleReview)
    }

    @Test fun newSharedImageInvalidatesOldPickerAndOcrCallbacks() {
        val gate = PhotoSearchRequestGate()
        val pickerRequest = gate.begin()
        val sharedRequest = gate.begin()
        assertFalse(gate.isCurrent(pickerRequest))
        assertTrue(gate.isCurrent(sharedRequest))

        val nextSharedRequest = gate.begin()
        assertFalse(gate.isCurrent(sharedRequest))
        assertTrue(gate.isCurrent(nextSharedRequest))
    }
}
