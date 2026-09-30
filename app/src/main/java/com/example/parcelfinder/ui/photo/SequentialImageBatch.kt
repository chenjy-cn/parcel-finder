package com.example.parcelfinder.ui.photo

import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.domain.pickup.ScreenshotCandidateMerger

internal data class ImageBatchOutcome<T>(
    val successes: List<Pair<Int, T>>,
    val failedCount: Int,
    val perImageMs: List<Long>,
    val totalMs: Long,
)

/** One image is fully processed before the next is decoded. No image or OCR text is retained here. */
internal class SequentialImageBatch<I, O>(private val elapsedMs: () -> Long) {
    suspend fun run(
        images: List<I>,
        onStart: (index: Int, total: Int) -> Unit,
        process: suspend (I) -> O,
    ): ImageBatchOutcome<O> {
        val start = elapsedMs()
        val successes = mutableListOf<Pair<Int, O>>()
        val durations = mutableListOf<Long>()
        var failed = 0
        images.forEachIndexed { index, image ->
            onStart(index + 1, images.size)
            val imageStart = elapsedMs()
            try {
                successes += (index + 1) to process(image)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed++
            } catch (_: OutOfMemoryError) {
                failed++
            }
            durations += (elapsedMs() - imageStart).coerceAtLeast(0)
        }
        return ImageBatchOutcome(successes, failed, durations, (elapsedMs() - start).coerceAtLeast(0))
    }
}

internal fun mergeBatchCandidates(groups: List<List<PickupCodeCandidate>>): List<PickupCodeCandidate> =
    ScreenshotCandidateMerger.merge(*groups.toTypedArray())

/** Keep equal-strength Shelf evidence for confirmation; a weaker POSSIBLE cannot override HIGH. */
internal fun batchImportEvidence(
    groups: List<List<PickupCodeCandidate>>,
    merged: List<PickupCodeCandidate>,
): List<PickupCodeCandidate> {
    val confidenceByCode = merged.associate { it.targetCode to it.confidence }
    return groups.flatten().filter { it.confidence == confidenceByCode[it.targetCode] }.distinct()
}
