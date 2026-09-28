package com.example.parcelfinder.domain.pickup

import android.graphics.Rect
import com.example.parcelfinder.ocr.OcrResult

data class PickupCodeMatchResult(
    val isMatch: Boolean,
    val targetCode: String,
    val matchedText: String? = null,
    val boundingBox: Rect? = null,
    val matchType: PickupCodeMatchType? = null,
    val matchingProcessingTimeNanos: Long,
)

data class MultiTargetMatchResult(
    val matches: List<PickupCodeMatchResult>,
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
        val batch = matchAll(listOf(targetCode), ocrResult)
        return batch.matches.firstOrNull() ?: PickupCodeMatchResult(
            isMatch = false,
            targetCode = PickupCodeRules.normalize(targetCode),
            matchingProcessingTimeNanos = batch.matchingProcessingTimeNanos,
        )
    }

    /** 对一份 OCR 结果只规范化一次，再产生 0..N 个独立目标命中。 */
    fun matchAll(targetCodes: List<String>, ocrResult: OcrResult): MultiTargetMatchResult {
        val startedAt = System.nanoTime()
        val normalizedOcrText = PickupCodeRules.normalize(ocrResult.text)
        val normalizedElements = ocrResult.elements.map { it to PickupCodeRules.normalize(it.text) }
        val matches = targetCodes.map(PickupCodeRules::normalize).distinct().mapNotNull { targetCode ->
            matchOne(targetCode, normalizedOcrText, normalizedElements, startedAt)
        }
        return MultiTargetMatchResult(matches, System.nanoTime() - startedAt)
    }

    private fun matchOne(
        normalizedTarget: String,
        normalizedOcrText: String,
        normalizedElements: List<Pair<com.example.parcelfinder.ocr.OcrTextElement, String>>,
        startedAt: Long,
    ): PickupCodeMatchResult? {
        val targetIsMatchable = TARGET_PATTERN.matches(normalizedTarget)
        if (!targetIsMatchable) return null
        val regex = targetRegex(normalizedTarget)
        val textMatch = regex.find(normalizedOcrText) ?: return null
        val matchingElement = normalizedElements.firstOrNull { (_, text) -> regex.containsMatchIn(text) }?.first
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

    private fun targetRegex(normalizedTarget: String): Regex = Regex(
        pattern = "(?<!\\d)${Regex.escape(normalizedTarget)}(?!\\d)",
    )

    private companion object {
        const val HYPHEN = '-'
        val TARGET_PATTERN = Regex("[0-9]+(?:-[0-9]+)*")
    }
}
