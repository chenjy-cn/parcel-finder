package com.example.parcelfinder.domain.pickup

import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrTextElement
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.junit.Test

@RunWith(AndroidJUnit4::class)
class MultiTargetBoundingBoxTest {
    @Test fun eachMatchKeepsItsOwnOcrElementRect() {
        val first = Rect(10, 20, 70, 50)
        val second = Rect(100, 120, 170, 150)
        val result = PickupCodeMatcher().matchAll(
            listOf("2432", "5821"),
            OcrResult(
                text = "2432\n5821",
                elements = listOf(OcrTextElement("2432", first), OcrTextElement("5821", second)),
                processingTimeMs = 1L,
            ),
        )
        assertEquals(first, result.matches.first { it.targetCode == "2432" }.boundingBox)
        assertEquals(second, result.matches.first { it.targetCode == "5821" }.boundingBox)
    }
}
