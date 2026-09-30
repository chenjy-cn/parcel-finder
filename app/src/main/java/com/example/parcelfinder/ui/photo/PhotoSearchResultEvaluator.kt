package com.example.parcelfinder.ui.photo

import com.example.parcelfinder.domain.pickup.PickupCodeMatcher
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.ocr.OcrResult

data class PhotoFoundTarget(val targetId: String, val imageRect: PhotoRect?)

data class PhotoSearchDetection(val found: List<PhotoFoundTarget>) {
    val foundCount: Int get() = found.size
    val imageRects: List<PhotoRect> get() = found.mapNotNull { it.imageRect }
}

/** 不复制 OCR 或匹配规则：只把现有 Matcher 的 Element 框转换成纯图片坐标。 */
class PhotoSearchResultEvaluator(
    private val matcher: PickupCodeMatcher = PickupCodeMatcher(),
) {
    fun evaluate(targets: List<SearchTarget>, result: OcrResult): PhotoSearchDetection {
        val matches = matcher.matchAll(targets.map { it.code }, result).matches
        return PhotoSearchDetection(matches.map { match ->
            val rect = match.boundingBox
            PhotoFoundTarget(
                targetId = match.targetCode,
                imageRect = rect?.let { PhotoRect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) },
            )
        })
    }
}
