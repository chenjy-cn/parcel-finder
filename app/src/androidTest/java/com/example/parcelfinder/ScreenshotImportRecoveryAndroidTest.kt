package com.example.parcelfinder

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.domain.pickup.PickupCodeExtractor
import com.example.parcelfinder.ocr.OcrBounds
import com.example.parcelfinder.ocr.OcrEngine
import com.example.parcelfinder.ocr.OcrInput
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrTextBlock
import com.example.parcelfinder.ocr.OcrTextElement
import com.example.parcelfinder.ocr.OcrTextLine
import com.example.parcelfinder.ui.photo.ScreenshotImportRecovery
import com.example.parcelfinder.ui.photo.ScreenshotRecoveryOutput
import com.example.parcelfinder.ui.photo.PhotoSearchRequestGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executor

/** Compiled in CI but intentionally not run on P40 during manual screenshot validation. */
@RunWith(AndroidJUnit4::class)
class ScreenshotImportRecoveryAndroidTest {
    @Test fun noisyElementIsCroppedReocrdAndUpgradedToHigh() {
        val noisy = "3A302-40128"
        val bounds = OcrBounds(100, 80, 220, 108)
        val first = OcrResult(noisy, emptyList(), 80, listOf(OcrTextBlock(noisy, null, listOf(
            OcrTextLine(noisy, null, listOf(OcrTextElement(noisy, null, bounds)), bounds),
        ))))
        val second = OcrResult("A302-4012", emptyList(), 40)
        val latin = ScriptedOcrEngine(ArrayDeque(listOf(first, second)))
        val chinese = ScriptedOcrEngine(ArrayDeque(listOf(
            OcrResult("", emptyList(), 50), OcrResult("", emptyList(), 25))))
        val original = Bitmap.createBitmap(400, 240, Bitmap.Config.ARGB_8888)
        var output: ScreenshotRecoveryOutput? = null
        ScreenshotImportRecovery(latin, chinese, PickupCodeExtractor(), Executor { it.run() }, true) {
            output = it.getOrThrow()
        }.start(original)

        assertEquals(2, latin.inputSizes.size)
        assertEquals(2, chinese.inputSizes.size)
        assertTrue(latin.inputSizes[1].first > bounds.width)
        assertTrue(latin.inputSizes[1].first <= 1200)
        assertEquals("4012", output!!.candidates.single().targetCode)
        assertEquals(ExtractionConfidence.HIGH, output!!.candidates.single().confidence)
        assertTrue(original.isRecycled)
    }

    @Test fun staleChineseCallbackAfterNewScreenshotCannotPublishOldReview() {
        val gate = PhotoSearchRequestGate()
        val oldRequest = gate.begin()
        val latin = ScriptedOcrEngine(ArrayDeque(listOf(OcrResult("", emptyList(), 20))))
        val chinese = DeferredOcrEngine()
        val original = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        var oldReviewPublished = false
        val recovery = ScreenshotImportRecovery(latin, chinese, PickupCodeExtractor(),
            Executor { it.run() }, true) {
            if (gate.isCurrent(oldRequest)) oldReviewPublished = true
        }
        recovery.start(original)
        assertFalse(original.isRecycled)
        gate.begin()
        recovery.cancel()
        chinese.complete(OcrResult("A302-4012", emptyList(), 20))
        assertFalse(oldReviewPublished)
        assertTrue(original.isRecycled)
    }

    private class ScriptedOcrEngine(private val results: ArrayDeque<OcrResult>) : OcrEngine {
        val inputSizes = mutableListOf<Pair<Int, Int>>()
        override fun process(input: OcrInput, callback: (Result<OcrResult>) -> Unit) {
            val bitmap = (input as OcrInput.BitmapImage).bitmap
            inputSizes += bitmap.width to bitmap.height
            callback(Result.success(results.removeFirst()))
        }
        override fun close() = Unit
    }

    private class DeferredOcrEngine : OcrEngine {
        private var callback: ((Result<OcrResult>) -> Unit)? = null
        override fun process(input: OcrInput, callback: (Result<OcrResult>) -> Unit) {
            this.callback = callback
        }
        fun complete(result: OcrResult) { callback!!.invoke(Result.success(result)) }
        override fun close() = Unit
    }
}
