package com.example.parcelfinder.ui.photo

import android.graphics.Rect
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrTextElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSearchResultEvaluatorTest {
    private val evaluator = PhotoSearchResultEvaluator()

    @Test fun singleTargetKeepsMatchingElementBox() {
        val result = evaluator.evaluate(targets("2432"), ocr("other 2432", "2432" to Rect(10, 20, 60, 45)))
        assertEquals(1, result.foundCount)
        // Android JVM mockable jar 不执行 Rect 拷贝构造；真实坐标在 Android Test 核验。
        assertEquals(1, result.imageRects.size)
    }

    @Test fun multipleTargetsKeepIndependentElementRects() {
        val result = evaluator.evaluate(
            targets("2432", "5821", "7356"),
            ocr("2432 5821 7356", "2432" to Rect(1, 2, 9, 8), "5821" to Rect(20, 4, 30, 9)),
        )
        assertEquals(3, result.foundCount)
        assertEquals(2, result.imageRects.size)
    }

    @Test fun boundaryNegativesDoNotMatch() {
        val result = evaluator.evaluate(targets("2432"), ocr("12432 24321 124321"))
        assertEquals(0, result.foundCount)
        assertTrue(result.imageRects.isEmpty())
    }

    @Test fun fullCodeMatchesTargetAndUsesWholeElementBox() {
        val result = evaluator.evaluate(targets("2432"), ocr("8-5-2432", "8-5-2432" to Rect(5, 7, 105, 28)))
        assertEquals(1, result.foundCount)
        assertEquals(1, result.imageRects.size)
    }

    @Test fun zeroMatchHasNoBoxes() {
        val result = evaluator.evaluate(targets("2432", "5821"), ocr("9999 8888"))
        assertEquals(0, result.foundCount)
        assertTrue(result.imageRects.isEmpty())
    }

    @Test fun duplicateTargetInputStillProducesOneMatch() {
        val result = evaluator.evaluate(targets("2432", "2432"), ocr("2432", "2432" to Rect(1, 1, 10, 10)))
        assertEquals(1, result.foundCount)
        assertEquals(1, result.imageRects.size)
    }

    private fun targets(vararg codes: String): List<SearchTarget> = codes.map { SearchTarget(it, it) }
    private fun ocr(text: String, vararg elements: Pair<String, Rect>): OcrResult = OcrResult(
        text = text,
        elements = elements.map { (value, rect) -> OcrTextElement(value, rect) },
        processingTimeMs = 40,
    )
}
