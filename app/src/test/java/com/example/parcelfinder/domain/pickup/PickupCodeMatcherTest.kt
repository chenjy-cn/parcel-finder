package com.example.parcelfinder.domain.pickup

import com.example.parcelfinder.ocr.OcrResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class PickupCodeMatcherTest(
    private val description: String,
    private val targetCode: String,
    private val recognizedText: String,
    private val expectedMatch: Boolean,
) {
    private val matcher = PickupCodeMatcher()

    @Test
    fun matchesUsingConservativeNumericBoundaries() {
        val result = matcher.match(
            targetCode = targetCode,
            ocrResult = OcrResult(
                text = recognizedText,
                elements = emptyList(),
                processingTimeMs = 0L,
            ),
        )

        assertEquals(description, expectedMatch, result.isMatch)
        assertNotNull(result.targetCode)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{index}: {0}")
        fun cases(): List<Array<Any>> = listOf(
            arrayOf("相同纯数字", "2432", "2432", true),
            arrayOf("完整码中的最后数字段", "2432", "8-5-2432", true),
            arrayOf("横杠周围有空格", "2432", "8 - 5 - 2432", true),
            arrayOf("中文标签后的独立数字段", "2432", "取件码 2432", true),
            arrayOf("空格分隔的独立数字段", "2432", "8 5 2432", true),
            arrayOf("相同完整码", "8-5-2432", "8-5-2432", true),
            arrayOf("完整码标准化空格", "8-5-2432", "8 - 5 - 2432", true),
            arrayOf("目标前后多余空格", " 2432 ", "  取件码   2432  ", true),
            arrayOf("不同号码", "2432", "2431", false),
            arrayOf("号码过短", "2432", "243", false),
            arrayOf("目标是较长数字的后缀", "2432", "12432", false),
            arrayOf("目标是另一较长数字的后缀", "2432", "32432", false),
            arrayOf("目标是较长数字的前缀一", "2432", "24321", false),
            arrayOf("目标是较长数字的前缀二", "2432", "24320", false),
            arrayOf("完整码第一段不同", "8-5-2432", "9-5-2432", false),
            arrayOf("完整码第二段不同", "8-5-2432", "8-6-2432", false),
            arrayOf("OCR 空字符串", "2432", "", false),
            arrayOf("OCR 只有空白", "2432", "   \n\t", false),
            arrayOf("异常分隔符", "8-5-2432", "8_5_2432", false),
            arrayOf("目标空字符串", "", "2432", false),
        )
    }
}
