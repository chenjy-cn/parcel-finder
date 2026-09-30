package com.example.parcelfinder.ui

import androidx.lifecycle.SavedStateHandle
import com.example.parcelfinder.domain.pickup.TargetAddResult
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParcelFinderShareImportTest {
    @Test fun sharedImageOpensImportWithoutClearingExistingTargets() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.updatePickupCode("2432")
        assertEquals(TargetAddResult.ADDED, vm.addTarget())

        vm.startSharedImageBatch(listOf("content://example/first"))

        assertEquals(ParcelFinderDestination.PHOTO_SEARCH, vm.destination)
        assertEquals(ScreenshotEntryMode.SHARED, vm.screenshotEntryMode)
        assertEquals(listOf("content://example/first"), vm.sharedImageRequest?.uriStrings)
        assertEquals(listOf("2432"), vm.targets.map { it.code })
    }

    @Test fun newWarmShareReplacesOnlyTransientImageRequest() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startSharedImageBatch(listOf("content://example/first"))
        val first = vm.sharedImageRequest!!
        vm.consumeSharedImageRequest(first.id)
        assertNull(vm.sharedImageRequest)

        vm.startSharedImageBatch(listOf("content://example/second"))
        val second = vm.sharedImageRequest!!
        assertTrue(second.id > first.id)
        assertEquals(listOf("content://example/second"), second.uriStrings)
        vm.consumeSharedImageRequest(first.id) // A stale completion must not consume the new share.
        assertEquals(second, vm.sharedImageRequest)
    }

    @Test fun invalidShareShowsImportFlowWithoutChangingTargets() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startSharedImageBatch(emptyList())
        assertEquals(ParcelFinderDestination.PHOTO_SEARCH, vm.destination)
        assertEquals(emptyList<String>(), vm.sharedImageRequest?.uriStrings)
        assertTrue(vm.targets.isEmpty())
        vm.endPhotoSearching()
        assertEquals(ParcelFinderDestination.HOME, vm.destination)
        assertNull(vm.sharedImageRequest)
    }

    @Test fun uriIsNotPersistedAndRestoredShareCanFailGracefully() {
        val state = SavedStateHandle()
        val first = ParcelFinderViewModel(state)
        first.startSharedImageBatch(listOf("content://example/transient"))
        val restored = ParcelFinderViewModel(state)
        assertEquals(ParcelFinderDestination.PHOTO_SEARCH, restored.destination)
        assertEquals(ScreenshotEntryMode.SHARED, restored.screenshotEntryMode)
        assertNull(restored.sharedImageRequest)
        assertFalse(state.keys().any { state.get<Any>(it)?.toString()?.contains("content://") == true })
    }

    @Test fun pickerEntryRemainsAvailableAfterShareBack() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startSharedImageBatch(listOf("content://example/first"))
        vm.endPhotoSearching()
        assertTrue(vm.startPhotoSearching())
        assertEquals(ScreenshotEntryMode.PICKER, vm.screenshotEntryMode)
        assertNull(vm.sharedImageRequest)
    }

    @Test fun sharedCandidateReviewRetainsDuplicateAndTwentyTargetRules() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.updatePickupCode("2432")
        vm.addTarget()
        vm.startSharedImageBatch(listOf("content://example/image"))
        assertEquals(ImportedTargetsResult(2, 1, 0),
            vm.addImportedTargets(listOf("2432", "4012", "3103").map { PickupCodeCandidate(it, it) }))
        assertEquals(listOf("2432", "4012", "3103"), vm.targets.map { it.code })

        val rest = (1000..1018).map(Int::toString)
        assertEquals(ImportedTargetsResult(17, 0, 2),
            vm.addImportedTargets(rest.map { PickupCodeCandidate(it, it) }))
        assertEquals(20, vm.targets.size)
    }
}
