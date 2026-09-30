package com.example.parcelfinder.ui

import androidx.lifecycle.SavedStateHandle
import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.domain.pickup.PickupCodeMatcher
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.domain.pickup.SearchTargetList
import com.example.parcelfinder.domain.pickup.TargetAddResult
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ui.photo.batchImportEvidence
import com.example.parcelfinder.ui.photo.mergeBatchCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase12AShelfAwareTargetsTest {
    private fun candidate(full: String, target: String) = PickupCodeCandidate(full, target)

    @Test fun manualTargetHasNoShelf() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.updatePickupCode("2432")
        assertEquals(TargetAddResult.ADDED, vm.addTarget())
        assertNull(vm.targets.single().shelfHint)
        assertEquals("2432", vm.targets.single().displayLabel)
    }

    @Test fun screenshotAlphabeticShelfIsSaved() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startPhotoSearching()
        assertEquals(ImportedTargetsResult(1, 0, 0),
            vm.addImportedTargets(listOf(candidate("F102-3103", "3103"))))
        assertEquals("F102", vm.targets.single().shelfHint)
        assertEquals("F102 · 3103", vm.targets.single().displayLabel)
    }

    @Test fun screenshotNumericShelfIsSaved() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startPhotoSearching()
        vm.addImportedTargets(listOf(candidate("4-3-6011", "6011")))
        assertEquals("4-3", vm.targets.single().shelfHint)
    }

    @Test fun leadingZeroTargetSurvives() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startPhotoSearching()
        vm.addImportedTargets(listOf(candidate("A1-7-0253", "0253")))
        assertEquals("0253", vm.targets.single().code)
        assertEquals("A1-7", vm.targets.single().shelfHint)
    }

    @Test fun screenshotEnrichesExistingManualTargetWithoutDuplicate() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.updatePickupCode("3103")
        vm.addTarget()
        vm.startPhotoSearching()
        assertEquals(ImportedTargetsResult(0, 0, 0, enriched = 1),
            vm.addImportedTargets(listOf(candidate("F102-3103", "3103"))))
        assertEquals(1, vm.targets.size)
        assertEquals("F102", vm.targets.single().shelfHint)
    }

    @Test fun manualDuplicateDoesNotRemoveShelfOrAddTarget() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startPhotoSearching()
        vm.addImportedTargets(listOf(candidate("F102-3103", "3103")))
        vm.endPhotoSearching()
        vm.updatePickupCode("3103")
        assertEquals(TargetAddResult.DUPLICATE, vm.addTarget())
        assertEquals(1, vm.targets.size)
        assertEquals("F102", vm.targets.single().shelfHint)
    }

    @Test fun deleteRemovesShelfMetadata() {
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startPhotoSearching()
        vm.addImportedTargets(listOf(candidate("F102-3103", "3103")))
        vm.endPhotoSearching()
        vm.removeTarget("3103")
        assertTrue(vm.targets.isEmpty())
    }

    @Test fun savedStateRestoresShelfThroughCameraAndBack() {
        val handle = SavedStateHandle()
        val vm = ParcelFinderViewModel(handle)
        vm.startPhotoSearching()
        vm.addImportedTargets(listOf(candidate("F102-3103", "3103")))
        assertTrue(vm.startCameraSearchFromImport())
        val restored = ParcelFinderViewModel(handle)
        assertEquals(ParcelFinderDestination.SEARCH, restored.destination)
        assertEquals("F102", restored.targets.single().shelfHint)
        restored.endSearching()
        assertEquals("F102", ParcelFinderViewModel(handle).targets.single().shelfHint)
    }

    @Test fun oldCodeListMigratesWithoutShelfOrCrash() {
        val handle = SavedStateHandle().apply {
            set("target_codes", arrayListOf("2432", "3103"))
        }
        assertEquals(listOf("2432", "3103"), ParcelFinderViewModel(handle).targets.map { it.code })
        assertTrue(ParcelFinderViewModel(handle).targets.all { it.shelfHint == null })
    }

    @Test fun oldInMemorySearchTargetListAndMalformedNewRecordsAreSafe() {
        val handle = SavedStateHandle().apply {
            set("target_codes", arrayListOf(SearchTarget("3103", "3103")))
            set("target_records_v1", arrayListOf("malformed"))
        }
        assertEquals("3103", ParcelFinderViewModel(handle).targets.single().code)
        assertNull(ParcelFinderViewModel(handle).targets.single().shelfHint)
    }

    @Test fun twentyTargetCapRemainsAndExistingTargetCanStillBeEnriched() {
        val existing = (1000 until 1020).map { SearchTarget(it.toString(), it.toString()) }
        assertEquals(TargetAddResult.LIMIT_REACHED, SearchTargetList.add(existing, "9999", "F102").second)
        val (enriched, result) = SearchTargetList.add(existing, "1000", "F102")
        assertEquals(TargetAddResult.ENRICHED, result)
        assertEquals(20, enriched.size)
        assertEquals("F102", enriched.first().shelfHint)
    }

    @Test fun cameraMatcherUsesOnlyTargetCodeAndStillFindsItWithoutShelfVisible() {
        val target = SearchTargetList.add(emptyList(), "3103", "F102").first.single()
        val matches = PickupCodeMatcher().matchAll(listOf(target.code), OcrResult("3103", emptyList(), 1))
        assertTrue(matches.matches.any { it.targetCode == "3103" })
        assertFalse(matches.matches.any { it.targetCode.contains("F102") })
    }

    @Test fun multiImageMergeRetainsDifferentTargetShelves() {
        val groups = listOf(
            listOf(candidate("F102-3103", "3103")),
            listOf(candidate("A302-4012", "4012"), candidate("4-3-6011", "6011")),
        )
        val merged = mergeBatchCandidates(groups)
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startSharedImageBatch(listOf("content://example/1", "content://example/2"))
        vm.addImportedTargets(batchImportEvidence(groups, merged))
        assertEquals(listOf("F102", "A302", "4-3"), vm.targets.map { it.shelfHint })
    }

    @Test fun sameCodeDifferentShelvesStayOneCameraTargetWithVisibleWarning() {
        val groups = listOf(
            listOf(candidate("F102-3103", "3103")),
            listOf(candidate("A302-3103", "3103")),
        )
        val vm = ParcelFinderViewModel(SavedStateHandle())
        vm.startPhotoSearching()
        val result = vm.addImportedTargets(batchImportEvidence(groups, mergeBatchCandidates(groups)))
        assertEquals(1, result.added)
        assertEquals(1, result.shelfConflicts)
        assertEquals(1, vm.targets.size)
        assertTrue(vm.targets.single().hasShelfConflict)
        assertTrue(vm.targets.single().displayLabel.contains("Shelf conflict"))
    }

    @Test fun highEvidenceExcludesWeakerPossibleShelf() {
        val high = candidate("F102-3103", "3103")
        val possible = candidate("A302-3103", "3103").copy(confidence = ExtractionConfidence.POSSIBLE)
        val groups = listOf(listOf(possible), listOf(high))
        assertEquals(listOf(high), batchImportEvidence(groups, mergeBatchCandidates(groups)))
    }

    @Test fun invalidShelfMetadataIsNotPersisted() {
        val target = SearchTargetList.add(emptyList(), "3103", "F102|phone:123").first.single()
        assertNull(target.shelfHint)
    }

    @Test fun shelfConflictMarkerSurvivesSavedStateRecreation() {
        val handle = SavedStateHandle()
        val vm = ParcelFinderViewModel(handle)
        vm.startPhotoSearching()
        vm.addImportedTargets(listOf(candidate("F102-3103", "3103"), candidate("A302-3103", "3103")))
        val restored = ParcelFinderViewModel(handle).targets.single()
        assertEquals("F102", restored.shelfHint)
        assertTrue(restored.hasShelfConflict)
        assertEquals(1, ParcelFinderViewModel(handle).targets.size)
    }

    @Test fun shelfMetadataDoesNotRearmFoundFeedbackOnRecreation() {
        val handle = SavedStateHandle()
        val vm = ParcelFinderViewModel(handle)
        vm.startPhotoSearching()
        vm.addImportedTargets(listOf(candidate("F102-3103", "3103")))
        assertTrue(vm.startCameraSearchFromImport())
        assertTrue(vm.onTargetMatched(1_000L))
        val restored = ParcelFinderViewModel(handle)
        assertFalse(restored.onTargetMatched(1_100L))
        assertEquals("F102", restored.targets.single().shelfHint)
    }
}
