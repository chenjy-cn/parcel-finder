package com.example.parcelfinder.domain.pickup

import android.graphics.Rect
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrTextElement

data class PickupCodeMatchResult(
    val isMatch: Boolean,
    val targetCode: String,
    val matchedText: String? = null,
    val boundingBox: Rect? = null,
    val matchType: PickupCodeMatchType? = null,
    val matchingProcessingTimeNanos: Long,
)

enum class PickupCodeMatchType {
    EXACT_TEXT,
    NORMALIZED_FULL_CODE,
    NUMERIC_TOKEN,
}

/**
 * 根据 OCR 结果判断当前画面是否包含用户目标取件码。
 *
 * 第一版采用保守的数字边界匹配，重点避免将 12432 误判成 2432。
 * Matcher 独立于具体 OCR SDK，未来替换识别引擎时不需要重写匹配规则。
 */
class PickupCodeMatcher {
    fun match(targetCode: String, ocrResult: OcrResult): PickupCodeMatchResult {
        val startedAt = System.nanoTime()
        val normalizedTarget = PickupCodeRules.normalize(targetCode)
        val normalizedOcrText = PickupCodeRules.normalize(ocrResult.text)
        val targetIsMatchable = TARGET_PATTERN.matches(normalizedTarget)
        val textMatch = if (targetIsMatchable) {
            targetRegex(normalizedTarget).find(normalizedOcrText)
        } else {
            null
        }

        if (textMatch == null) {
            return noMatch(
                targetCode = normalizedTarget,
                startedAt = startedAt,
            )
        }

        val matchingElement = ocrResult.elements.firstOrNull { element ->
            targetRegex(normalizedTarget).containsMatchIn(
                PickupCodeRules.normalize(element.text),
            )
        }
        val matchType = when {
            normalizedOcrText == normalizedTarget -> PickupCodeMatchType.EXACT_TEXT
            HYPHEN in normalizedTarget -> PickupCodeMatchType.NORMALIZED_FULL_CODE
            else -> PickupCodeMatchType.NUMERIC_TOKEN
        }

        return PickupCodeMatchResult(
            isMatch = true,
            targetCode = normalizedTarget,
            matchedText = matchingElement?.text?.trim()?.ifEmpty { null } ?: textMatch.value,
            boundingBox = matchingElement?.boundingBox?.let(::Rect),
            matchType = matchType,
            matchingProcessingTimeNanos = System.nanoTime() - startedAt,
        )
    }

    private fun noMatch(
        targetCode: String,
        startedAt: Long,
    ): PickupCodeMatchResult = PickupCodeMatchResult(
        isMatch = false,
        targetCode = targetCode,
        matchingProcessingTimeNanos = System.nanoTime() - startedAt,
    )

    private fun targetRegex(normalizedTarget: String): Regex = Regex(
        pattern = "(?<!\\d)${Regex.escape(normalizedTarget)}(?!\\d)",
    )

    private companion object {
        const val HYPHEN = '-'
        val TARGET_PATTERN = Regex("[0-9]+(?:-[0-9]+)*")
    }
}
