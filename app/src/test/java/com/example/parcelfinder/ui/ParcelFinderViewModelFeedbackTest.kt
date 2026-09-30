package com.example.parcelfinder.ui

import androidx.lifecycle.SavedStateHandle
import com.example.parcelfinder.domain.feedback.FoundFeedbackState
import com.example.parcelfinder.domain.pickup.TargetAddResult
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParcelFinderViewModelFeedbackTest {
    @Test fun emptyTargetListCannotStartMeaninglessCameraSearch() {
        val viewModel = ParcelFinderViewModel(SavedStateHandle())
        assertFalse(viewModel.startSearching())
        assertEquals(ParcelFinderDestination.HOME, viewModel.destination)
        assertTrue(viewModel.startPhotoSearching())
        assertFalse(viewModel.startCameraSearchFromImport())
        assertEquals(ParcelFinderDestination.PHOTO_SEARCH, viewModel.destination)
    }

    @Test
    fun restoredSearchSessionDoesNotRepeatFoundFeedback() {
        val savedState = SavedStateHandle()
        val firstViewModel = ParcelFinderViewModel(savedState)
        firstViewModel.updatePickupCode("2432")
        firstViewModel.startSearching()
        assertTrue(firstViewModel.onTargetMatched(1_000L))

        val restoredViewModel = ParcelFinderViewModel(savedState)
        assertEquals(ParcelFinderDestination.SEARCH, restoredViewModel.destination)
        assertEquals("2432", restoredViewModel.targets.single().code)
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

    @Test
    fun targetListAndPerTargetFoundStateSurviveRecreation() {
        val handle = SavedStateHandle()
        val first = ParcelFinderViewModel(handle)
        first.updatePickupCode("2432")
        assertEquals(TargetAddResult.ADDED, first.addTarget())
        first.updatePickupCode("5821")
        assertEquals(TargetAddResult.ADDED, first.addTarget())
        assertTrue(first.startSearching())
        assertTrue(first.onFrameMatches(setOf("2432"), 1_000L))

        val restored = ParcelFinderViewModel(handle)
        assertEquals(ParcelFinderDestination.SEARCH, restored.destination)
        assertEquals(listOf("2432", "5821"), restored.targets.map { it.code })
        assertEquals(FoundFeedbackState.FOUND, restored.targetStates["2432"])
        assertEquals(FoundFeedbackState.SEARCHING, restored.targetStates["5821"])
        assertFalse(restored.onFrameMatches(setOf("2432"), 1_100L))
        assertTrue(restored.onFrameMatches(setOf("2432", "5821"), 1_200L))
        assertTrue(restored.targetStates.values.all { it == FoundFeedbackState.FOUND })

        restored.endSearching()
        assertEquals(ParcelFinderDestination.HOME, restored.destination)
        assertEquals(listOf("2432", "5821"), restored.targets.map { it.code })
        restored.removeTarget("5821")
        assertEquals(listOf("2432"), restored.targets.map { it.code })
    }

    @Test
    fun duplicateAndInvalidCodesAreNotAdded() {
        val viewModel = ParcelFinderViewModel(SavedStateHandle())
        viewModel.updatePickupCode("2432")
        assertEquals(TargetAddResult.ADDED, viewModel.addTarget())
        viewModel.updatePickupCode(" 2432 ")
        assertEquals(TargetAddResult.DUPLICATE, viewModel.addTarget())
        viewModel.updatePickupCode("abc")
        assertEquals(TargetAddResult.INVALID, viewModel.addTarget())
        assertEquals(1, viewModel.targets.size)
    }

    @Test
    fun screenshotImportCanStartWithEmptyTargetsAndRetainsTargetsWhenReturningHome() {
        val handle = SavedStateHandle()
        val first = ParcelFinderViewModel(handle)
        assertTrue(first.startPhotoSearching())
        assertEquals(ParcelFinderDestination.PHOTO_SEARCH, first.destination)
        assertTrue(first.targets.isEmpty())
        assertEquals(ImportedTargetsResult(1, 0, 0),
            first.addImportedTargets(listOf(PickupCodeCandidate("6011", "6011"))))

        val restored = ParcelFinderViewModel(handle)
        assertEquals(ParcelFinderDestination.PHOTO_SEARCH, restored.destination)
        assertEquals(listOf("6011"), restored.targets.map { it.code })
        restored.endPhotoSearching()
        assertEquals(ParcelFinderDestination.HOME, restored.destination)
        assertEquals(listOf("6011"), restored.targets.map { it.code })
    }

    @Test fun screenshotImportReusesDuplicateHandling() {
        val viewModel = ParcelFinderViewModel(SavedStateHandle())
        viewModel.startPhotoSearching()
        assertEquals(ImportedTargetsResult(2, 1, 0), viewModel.addImportedTargets(
            listOf("6011", "7252", "6011", " 6011 ").map { PickupCodeCandidate(it, it) }))
        assertEquals(listOf("6011", "7252"), viewModel.targets.map { it.code })
    }

    @Test fun screenshotImportStopsAtTwentyTargets() {
        val viewModel = ParcelFinderViewModel(SavedStateHandle())
        viewModel.startPhotoSearching()
        val codes = (1000..1021).map(Int::toString)
        assertEquals(ImportedTargetsResult(20, 0, 2),
            viewModel.addImportedTargets(codes.map { PickupCodeCandidate(it, it) }))
        assertEquals(20, viewModel.targets.size)
    }

    @Test fun cameraSearchAfterImportDoesNotAddUnsubmittedDraft() {
        val viewModel = ParcelFinderViewModel(SavedStateHandle())
        viewModel.updatePickupCode("9999")
        viewModel.startPhotoSearching()
        viewModel.addImportedTargets(listOf(PickupCodeCandidate("6011", "6011")))
        assertTrue(viewModel.startCameraSearchFromImport())
        assertEquals(ParcelFinderDestination.SEARCH, viewModel.destination)
        assertEquals(listOf("6011"), viewModel.targets.map { it.code })
    }
}
