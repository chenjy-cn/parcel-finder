package com.example.parcelfinder.domain.pickup

/** Screenshot-only last resort. A clipped code is never promoted to HIGH from one noisy OCR pass. */
object NoisyAlphanumericRecovery {
    // At most one extraneous digit on either side of a letter-led shelf + four-digit target.
    // The full noisy token must end here; long numbers cannot be sliced into a target.
    private val noisyCode = Regex(
        "(?<![A-Za-z0-9])([0-9]?)([A-Za-z][A-Za-z0-9]{1,4})\\s*[-–—－−]\\s*([0-9]{4})([0-9]?)(?![A-Za-z0-9])",
    )

    fun possibleIn(text: String): List<PickupCodeCandidate> = noisyCode.findAll(normalize(text)).mapNotNull { match ->
        val leftNoise = match.groupValues[1]
        val shelf = match.groupValues[2]
        val target = match.groupValues[3]
        val rightNoise = match.groupValues[4]
        if ((leftNoise.isEmpty() && rightNoise.isEmpty()) || shelf.none(Char::isDigit)) null
        else PickupCodeCandidate(
            fullCode = "$shelf-$target",
            targetCode = target,
            confidence = ExtractionConfidence.POSSIBLE,
            shelfHint = shelf,
            formatFamily = PickupCodeFormatFamily.ALPHANUMERIC_SHELF_PLUS_TARGET,
        )
    }.distinctBy { it.targetCode }.toList()

    private fun normalize(text: String): String = buildString(text.length) {
        text.forEach { char ->
            append(when (char) {
                in '０'..'９' -> ('0'.code + char.code - '０'.code).toChar()
                in 'Ａ'..'Ｚ' -> ('A'.code + char.code - 'Ａ'.code).toChar()
                in 'ａ'..'ｚ' -> ('a'.code + char.code - 'ａ'.code).toChar()
                else -> char
            })
        }
    }
}

/** Pass 1 evidence is retained; a later HIGH result upgrades POSSIBLE for the same target. */
object ScreenshotCandidateMerger {
    fun merge(vararg groups: List<PickupCodeCandidate>): List<PickupCodeCandidate> {
        val byTarget = linkedMapOf<String, PickupCodeCandidate>()
        groups.forEach { group ->
            group.forEach { candidate ->
                val existing = byTarget[candidate.targetCode]
                if (existing == null || strength(candidate) > strength(existing)) {
                    byTarget[candidate.targetCode] = candidate
                }
            }
        }
        return byTarget.values.toList()
    }

    fun mergeSourced(evidence: List<SourcedPickupCodeCandidate>): List<MergedPickupCodeCandidate> {
        val byTarget = linkedMapOf<String, MergedPickupCodeCandidate>()
        evidence.forEach { item ->
            val target = item.candidate.targetCode
            val existing = byTarget[target]
            byTarget[target] = when {
                existing == null -> MergedPickupCodeCandidate(item.candidate, setOf(item.source))
                strength(item.candidate) > strength(existing.candidate) ->
                    MergedPickupCodeCandidate(item.candidate,
                        if (item.candidate.fullCode == existing.candidate.fullCode)
                            existing.sources + item.source else setOf(item.source))
                item.candidate.fullCode == existing.candidate.fullCode ->
                    existing.copy(sources = existing.sources + item.source)
                else -> existing
            }
        }
        return byTarget.values.toList()
    }

    private fun strength(candidate: PickupCodeCandidate): Int {
        val confidence = if (candidate.confidence == ExtractionConfidence.HIGH) 100 else 0
        val family = when (candidate.formatFamily) {
            PickupCodeFormatFamily.ALPHANUMERIC_THREE_PART -> 30
            PickupCodeFormatFamily.ALPHANUMERIC_SHELF_PLUS_TARGET -> 20
            PickupCodeFormatFamily.NUMERIC_THREE_PART -> 10
        }
        return confidence + family + candidate.shelfHint.length.coerceAtMost(9)
    }
}

enum class ScreenshotRecognizerSource { LATIN, CHINESE, ROI_LATIN, ROI_CHINESE, NOISY_FALLBACK }

data class SourcedPickupCodeCandidate(
    val candidate: PickupCodeCandidate,
    val source: ScreenshotRecognizerSource,
)

data class MergedPickupCodeCandidate(
    val candidate: PickupCodeCandidate,
    val sources: Set<ScreenshotRecognizerSource>,
)
