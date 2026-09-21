package com.example.parcelfinder.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.parcelfinder.domain.pickup.PickupCodeMatcher
import com.example.parcelfinder.ocr.mlkit.MlKitOcrEngine
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MlKitOcrEngineTest {
    private val ocrEngine = MlKitOcrEngine()
    private val matcher = PickupCodeMatcher()

    @After
    fun closeEngine() {
        ocrEngine.close()
    }

    @Test
    fun recognizesAndMatchesNumericPickupCode() {
        val result = recognizeGeneratedText("2432")
        val matchResult = matcher.match("2432", result)

        assertTrue("实际识别结果：${result.text}", result.text.contains("2432"))
        assertTrue(matchResult.isMatch)
        assertTrue(matchResult.boundingBox != null)
        assertTrue(result.elements.any { it.boundingBox != null })
        assertTrue(result.processingTimeMs >= 0L)
    }

    @Test
    fun recognizesFullCodeAndMatchesItsLastNumericToken() {
        val result = recognizeGeneratedText("8-5-2432")
        val matchResult = matcher.match("2432", result)

        assertTrue("实际识别结果：${result.text}", result.text.contains("8-5-2432"))
        assertTrue(matchResult.isMatch)
        assertTrue(matchResult.boundingBox != null)
        assertTrue(result.elements.any { it.boundingBox != null })
    }

    @Test
    fun doesNotMatchTargetInsideLongerNumber() {
        val result = recognizeGeneratedText("12432")

        assertTrue("实际识别结果：${result.text}", result.text.contains("12432"))
        assertFalse(matcher.match("2432", result).isMatch)
    }

    @Test
    fun doesNotMatchDifferentPickupCode() {
        val result = recognizeGeneratedText("2431")

        assertTrue("实际识别结果：${result.text}", result.text.contains("2431"))
        assertFalse(matcher.match("2432", result).isMatch)
    }

    private fun recognizeGeneratedText(text: String): OcrResult {
        val bitmap = createTextBitmap(text)
        val completion = CountDownLatch(1)
        val outcome = AtomicReference<Result<OcrResult>>()

        ocrEngine.process(OcrInput.BitmapImage(bitmap)) { result ->
            outcome.set(result)
            completion.countDown()
        }

        assertTrue("OCR 在限定时间内没有返回", completion.await(20, TimeUnit.SECONDS))
        bitmap.recycle()
        return requireNotNull(outcome.get()).getOrThrow()
    }

    /** 在测试进程内生成无版权、无隐私信息的小型 OCR 输入图片。 */
    private fun createTextBitmap(text: String): Bitmap {
        val bitmap = Bitmap.createBitmap(1_600, 500, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            textSize = 220f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val verticalCenter = bitmap.height / 2f - (paint.ascent() + paint.descent()) / 2f
        canvas.drawText(text, bitmap.width / 2f, verticalCenter, paint)
        return bitmap
    }
}
