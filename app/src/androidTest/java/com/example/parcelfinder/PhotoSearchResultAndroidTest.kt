package com.example.parcelfinder

import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrTextElement
import com.example.parcelfinder.ui.photo.PhotoRect
import com.example.parcelfinder.ui.photo.PhotoSearchResultEvaluator
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** 在真实 Android Rect 实现上核验 Matcher Element 框的逐值传递；Phase 11A 不运行 connected 测试。 */
@RunWith(AndroidJUnit4::class)
class PhotoSearchResultAndroidTest {
    @Test fun matchingElementRectBecomesPhotoSourceRect() {
        val detection = PhotoSearchResultEvaluator().evaluate(
            listOf(SearchTarget("2432", "2432")),
            OcrResult("2432", listOf(OcrTextElement("2432", Rect(10, 20, 60, 45))), 40),
        )
        assertEquals(listOf(PhotoRect(10f, 20f, 60f, 45f)), detection.imageRects)
    }
}
