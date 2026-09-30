package com.example.parcelfinder.ui.photo

import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectedImportCandidatesTest {
    private val candidates = (1..11).map {
        val code = (1000 + it).toString()
        PickupCodeCandidate("A1-$code", code, shelfHint = "A1")
    }

    @Test fun wholeSelectionIncludesAllElevenCandidates() {
        assertEquals(candidates, selectedImportCandidates(candidates, candidates.map { it.targetCode }.toSet()))
    }

    @Test fun deselectingAllProducesNoSubmission() {
        assertTrue(selectedImportCandidates(candidates, emptySet()).isEmpty())
    }

    @Test fun selectedTailIsNotLimitedToFirstVisibleCandidates() {
        assertEquals(candidates.takeLast(2), selectedImportCandidates(candidates,
            candidates.takeLast(2).map { it.targetCode }.toSet()))
    }

    @Test fun preservesShelfEvidenceAndHonorsExplicitPossibleSelection() {
        val high = candidates.first()
        val anotherShelf = high.copy(fullCode = "B2-${high.targetCode}", shelfHint = "B2")
        val possible = candidates.last().copy(confidence = ExtractionConfidence.POSSIBLE)
        val all = listOf(high, anotherShelf, possible)
        assertEquals(listOf(high, anotherShelf), selectedImportCandidates(all, setOf(high.targetCode)))
        assertEquals(all, selectedImportCandidates(all, setOf(high.targetCode, possible.targetCode)))
    }
}
