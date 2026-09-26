package com.example.parcelfinder.ui

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParcelFinderViewModelFeedbackTest {
    @Test
    fun restoredSearchSessionDoesNotRepeatFoundFeedback() {
        val savedState = SavedStateHandle()
        val firstViewModel = ParcelFinderViewModel(savedState)
        firstViewModel.updatePickupCode("2432")
        firstViewModel.startSearching()
        assertTrue(firstViewModel.onTargetMatched(1_000L))

        val restoredViewModel = ParcelFinderViewModel(savedState)
        assertEquals(ParcelFinderDestination.SEARCH, restoredViewModel.destination)
        assertEquals("2432", restoredViewModel.pickupCode)
        assertFalse(restoredViewModel.onTargetMatched(1_100L))
    }

    @Test
    fun endingAndRestartingSearchRearmsFeedback() {
        val viewModel = ParcelFinderViewModel(SavedStateHandle())
        viewModel.updatePickupCode("2432")
        viewModel.startSearching()
        assertTrue(viewModel.onTargetMatched(1_000L))
        viewModel.endSearching()
        assertEquals(ParcelFinderDestination.HOME, viewModel.destination)
        viewModel.startSearching()
        assertTrue(viewModel.onTargetMatched(1_100L))
    }
}
