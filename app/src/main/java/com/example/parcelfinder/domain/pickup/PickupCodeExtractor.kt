package com.example.parcelfinder.domain.pickup

import com.example.parcelfinder.ocr.OcrBounds
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrTextBlock
import com.example.parcelfinder.ocr.OcrTextElement
import com.example.parcelfinder.ocr.OcrTextLine
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ExtractionConfidence { HIGH, POSSIBLE }
enum class ExtractionStrategy {
    EXACT_LINE, BLOCK_TEXT, ELEMENT_SEQUENCE, SEPARATOR_LOSS, CROSS_LINE,
    NOISY_ALPHANUMERIC_RECOVERY,
}
enum class PickupCodeFormatFamily {
    NUMERIC_THREE_PART,
    ALPHANUMERIC_THREE_PART,
    ALPHANUMERIC_SHELF_PLUS_TARGET,
}

data class PickupCodeCandidate(
    val fullCode: String,
    val targetCode: String,
    val confidence: ExtractionConfidence = ExtractionConfidence.HIGH,
    val shelfHint: String = fullCode.substringBeforeLast('-', ""),
    val formatFamily: PickupCodeFormatFamily = PickupCodeFormatFamily.NUMERIC_THREE_PART,
)

/** Only retained by the current Debug screenshot screen, never logged or persisted. */
data class CandidateDiagnostic(
    val strategy: ExtractionStrategy,
    val normalizedStructure: String,
    val accepted: Boolean,
    val reason: String,
    val confidence: ExtractionConfidence? = null,
    val matchedSubstring: String? = null,
    val targetCode: String? = null,
    val shelfHint: String? = null,
    val formatFamily: PickupCodeFormatFamily? = null,
    val pass: String? = null,
)

data class PickupCodeExtractionReport(
    val candidates: List<PickupCodeCandidate>,
    val diagnostics: List<CandidateDiagnostic>,
)

internal data class ElementBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = bottom - top
    val width: Int get() = right - left
}

internal data class PickupCodeOcrElement(val text: String, val bounds: ElementBounds?)

internal data class StructuredCodeMatch(
    val match: MatchResult,
    val formatFamily: PickupCodeFormatFamily,
    val fullCode: String,
    val shelfHint: String,
    val targetCode: String,
) {
    val range: IntRange get() = match.range
    val value: String get() = match.value
}

/** One final-digit boundary contract shared by Line, Block, Element and Cross-line scans. */
internal object StructuredPickupCodeDetector {
    // Letters, Chinese characters and OCR junk may touch a code; another digit may not.
    private const val NUMERIC = "(?<![0-9])([0-9]{1,2})"
    // HIGH requires a leading letter. A leading OCR digit (e.g. 3A302) is
    // ambiguous and belongs to screenshot-only POSSIBLE recovery instead.
    private const val ALPHANUMERIC = "(?<![A-Za-z0-9])([A-Za-z][A-Za-z0-9]{1,4})"
    private const val POSITION = "([A-Za-z0-9]{1,2})"
    private const val TARGET = "([0-9]{4})(?![0-9])"
    private const val DASH = "\\s*-\\s*"
    private const val WEAK_DASH = "\\s*[_/|.·]\\s*"

    private fun patterns(separator: String) = listOf(
        PickupCodeFormatFamily.ALPHANUMERIC_THREE_PART to
            Regex("$ALPHANUMERIC$separator$POSITION$separator$TARGET"),
        PickupCodeFormatFamily.ALPHANUMERIC_SHELF_PLUS_TARGET to
            Regex("$ALPHANUMERIC$separator$TARGET"),
        PickupCodeFormatFamily.NUMERIC_THREE_PART to
            Regex("$NUMERIC$separator([0-9]{1,2})$separator$TARGET"),
    )

    private val high = patterns(DASH)
    private val weak = patterns(WEAK_DASH)

    fun highIn(text: String): Sequence<StructuredCodeMatch> = detect(text, high)
    fun weakIn(text: String): Sequence<StructuredCodeMatch> = detect(text, weak)

    fun numericBare(match: MatchResult): StructuredCodeMatch = from(match, PickupCodeFormatFamily.NUMERIC_THREE_PART)

    private fun detect(text: String, patterns: List<Pair<PickupCodeFormatFamily, Regex>>): Sequence<StructuredCodeMatch> {
        val all = patterns.flatMap { (family, pattern) ->
            pattern.findAll(text).mapNotNull { match ->
                val prefix = match.groupValues[1]
                if (family != PickupCodeFormatFamily.NUMERIC_THREE_PART &&
                    (prefix.none(Char::isLetter) || prefix.none(Char::isDigit))) return@mapNotNull null
                // A position containing letters only is too weak as a three-part structure.
                if (family == PickupCodeFormatFamily.ALPHANUMERIC_THREE_PART &&
                    match.groupValues[2].none(Char::isDigit)) null else from(match, family)
            }.toList()
        }.sortedWith(compareBy<StructuredCodeMatch> { it.range.first }.thenByDescending { it.value.length })
        val accepted = mutableListOf<StructuredCodeMatch>()
        all.forEach { candidate ->
            if (accepted.none { it.range.first <= candidate.range.last && candidate.range.first <= it.range.last }) {
                accepted += candidate
            }
        }
        return accepted.asSequence()
    }

    private fun from(match: MatchResult, family: PickupCodeFormatFamily): StructuredCodeMatch {
        val groups = match.groupValues.drop(1)
        val shelf = groups.dropLast(1).joinToString("-")
        val target = groups.last()
        return StructuredCodeMatch(match, family, "$shelf-$target", shelf, target)
    }
}

/** Offline screenshot extraction: structure → normalization → strategies → merge → review confidence. */
class PickupCodeExtractor {
    private val threeBareGroups = Regex("^\\s*([0-9]{1,2})\\s+([0-9]{1,2})\\s+([0-9]{4})\\s*$")
    private val pickupCue = Regex("取件|取货|提货|凭|驿站|包裹|pickup", RegexOption.IGNORE_CASE)
    private val unrelatedCue = Regex("电话|手机|联系|热线|订单号|运单号|快递单号|金额|价格|日期|phone|tel\\b", RegexOption.IGNORE_CASE)

    fun extract(result: OcrResult): List<PickupCodeCandidate> = analyze(result, debugDiagnostics = false).candidates

    fun extractDetailed(result: OcrResult): PickupCodeExtractionReport = analyze(result, debugDiagnostics = true)

    private fun analyze(result: OcrResult, debugDiagnostics: Boolean): PickupCodeExtractionReport {
        val collector = Collector(debugDiagnostics)
        val blocks = structure(result)

        // A: exact line, full scan. No first-match return and no Chinese-cue requirement.
        blocks.forEach { block ->
            block.lines.forEach { line ->
                val normalized = normalize(line.text)
                val matches = StructuredPickupCodeDetector.highIn(normalized).toList()
                matches.forEach { collector.consider(it, normalized, ExtractionStrategy.EXACT_LINE, ExtractionConfidence.HIGH) }
                StructuredPickupCodeDetector.weakIn(normalized).forEach { match ->
                    val context = context(normalized, match.range.first, match.range.last)
                    if (normalized.trim() == match.value.trim() || pickupCue.containsMatchIn(context)) {
                        collector.consider(match, normalized, ExtractionStrategy.SEPARATOR_LOSS, ExtractionConfidence.POSSIBLE)
                    } else collector.reject(ExtractionStrategy.SEPARATOR_LOSS, match.value, "weak separator without isolated code or pickup context")
                }
                if (matches.isEmpty() && normalized.any(Char::isDigit)) {
                    collector.note(ExtractionStrategy.EXACT_LINE, normalized, "no supported structured code in this Line")
                }
            }
        }

        // B: normalized full TextBlock in ML Kit reading order. Newlines may occur inside a code.
        blocks.forEach { block ->
            val normalized = block.lines.joinToString("\n") { normalize(it.text) }
            StructuredPickupCodeDetector.highIn(normalized).forEach { match ->
                val firstLine = lineAt(normalized, match.range.first)
                val lastLine = lineAt(normalized, match.range.last)
                val involved = block.lines.subList(firstLine, lastLine + 1)
                if (firstLine != lastLine && !crossLineGeometry(involved)) {
                    collector.reject(ExtractionStrategy.BLOCK_TEXT, match.value, "cross-line geometry is not adjacent")
                } else {
                    collector.consider(match, normalized, ExtractionStrategy.BLOCK_TEXT, ExtractionConfidence.HIGH)
                }
            }
        }

        // C/D: reconstruct each Line's nearby Elements. Bare numeric separator loss requires
        // three distinct adjacent Elements with real geometry, not arbitrary screenshot numbers.
        blocks.forEach { block ->
            block.lines.forEach { line ->
                val ordered = orderedElements(line.elements)
                reconstructTokens(ordered).forEach { fragment ->
                    val normalized = normalize(fragment)
                    StructuredPickupCodeDetector.highIn(normalized).forEach {
                        collector.consider(it, normalized, ExtractionStrategy.ELEMENT_SEQUENCE, ExtractionConfidence.HIGH,
                            contextOverride = normalize(line.text))
                    }
                    StructuredPickupCodeDetector.weakIn(normalized).forEach {
                        collector.consider(it, normalized, ExtractionStrategy.SEPARATOR_LOSS, ExtractionConfidence.POSSIBLE,
                            contextOverride = normalize(line.text))
                    }
                }
                ordered.windowed(3).forEach { window ->
                    val raw = window.joinToString(" ") { normalize(it.text) }
                    val match = threeBareGroups.matchEntire(raw) ?: return@forEach
                    if (window.all { it.bounds != null } && near(window[0].bounds!!, window[1].bounds!!) &&
                        near(window[1].bounds!!, window[2].bounds!!) && compact(window)
                    ) {
                        collector.consider(StructuredPickupCodeDetector.numericBare(match), raw,
                            ExtractionStrategy.SEPARATOR_LOSS, ExtractionConfidence.POSSIBLE,
                            contextOverride = normalize(line.text))
                    } else collector.reject(ExtractionStrategy.SEPARATOR_LOSS, raw, "missing or non-adjacent Element geometry")
                }
            }
        }

        // E: neighboring Lines in the same Block, using their Element sequence when Line.text
        // itself lost a separator. Never crosses TextBlock or distant/misaligned Lines.
        blocks.forEach { block ->
            block.lines.windowed(2).forEach { pair ->
                val first = pair[0]
                val second = pair[1]
                val source = normalize(first.elements.joinToString(" ") { it.text } + "\n" +
                    second.elements.joinToString(" ") { it.text })
                StructuredPickupCodeDetector.highIn(source).forEach { match ->
                    if (!crossLineGeometry(pair)) {
                        collector.reject(ExtractionStrategy.CROSS_LINE, match.value, "Lines too far apart or misaligned")
                    } else {
                        collector.consider(match, source, ExtractionStrategy.CROSS_LINE, ExtractionConfidence.HIGH)
                    }
                }
            }
        }
        return collector.report()
    }

    private fun structure(result: OcrResult): List<OcrTextBlock> = when {
        result.blocks.isNotEmpty() -> result.blocks
        result.text.isNotBlank() -> listOf(OcrTextBlock(
            result.text, null,
            result.text.lines().map { OcrTextLine(it, null, emptyList()) },
        ))
        else -> listOf(OcrTextBlock("", null,
            result.elements.map { OcrTextLine(it.text, it.boundingBox, listOf(it)) }))
    }

    private fun normalize(text: String): String = buildString(text.length) {
        text.forEach { char ->
            append(when (char) {
                in '０'..'９' -> ('0'.code + char.code - '０'.code).toChar()
                in 'Ａ'..'Ｚ' -> ('A'.code + char.code - 'Ａ'.code).toChar()
                in 'ａ'..'ｚ' -> ('a'.code + char.code - 'ａ'.code).toChar()
                '–', '—', '－', '−' -> '-'
                '\u00a0', '\u3000' -> ' '
                else -> char
            })
        }
    }

    private fun orderedElements(elements: List<OcrTextElement>): List<PickupCodeOcrElement> {
        val converted = elements.map { element ->
            val bounds = element.geometry?.let { ElementBounds(it.left, it.top, it.right, it.bottom) }
                ?: element.boundingBox?.let { ElementBounds(it.left, it.top, it.right, it.bottom) }
            PickupCodeOcrElement(element.text, bounds)
        }
        return if (converted.all { it.bounds != null }) converted.sortedBy { it.bounds!!.left } else converted
    }

    internal fun reconstructTokens(elements: List<PickupCodeOcrElement>): List<String> {
        if (elements.isEmpty()) return emptyList()
        val fragments = mutableListOf<String>()
        val current = StringBuilder()
        var previous: ElementBounds? = null
        elements.forEach { element ->
            if (current.isNotEmpty() && previous != null && element.bounds != null && !near(previous, element.bounds)) {
                fragments += current.toString()
                current.clear()
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(element.text)
            previous = element.bounds
        }
        if (current.isNotEmpty()) fragments += current.toString()
        return fragments
    }

    private fun near(left: ElementBounds, right: ElementBounds): Boolean {
        val short = min(left.height, right.height).coerceAtLeast(1)
        val tall = max(left.height, right.height)
        val overlap = min(left.bottom, right.bottom) - max(left.top, right.top)
        val gap = right.left - left.right
        return tall <= short * 2 && overlap >= short / 3 && gap >= -tall && gap <= tall * 3 / 2
    }

    private fun compact(window: List<PickupCodeOcrElement>): Boolean {
        val first = window.first().bounds ?: return false
        val last = window.last().bounds ?: return false
        val height = window.maxOf { it.bounds!!.height }.coerceAtLeast(1)
        return last.right - first.left <= height * 10
    }

    private fun crossLineGeometry(lines: List<OcrTextLine>): Boolean {
        if (lines.size < 2) return true
        return lines.zipWithNext().all { (upper, lower) ->
            val a = upper.geometry ?: return@all false
            val b = lower.geometry ?: return@all false
            val height = max(a.height, b.height).coerceAtLeast(1)
            val verticalGap = b.top - a.bottom
            val horizontalOverlap = min(a.right, b.right) - max(a.left, b.left)
            verticalGap >= -height / 2 && verticalGap <= height * 3 / 2 &&
                (horizontalOverlap > 0 || abs(a.left - b.left) <= height * 3)
        }
    }

    private fun lineAt(text: String, offset: Int): Int = text.take(offset).count { it == '\n' }

    private fun context(text: String, first: Int, last: Int): String {
        val lineStart = text.lastIndexOf('\n', (first - 1).coerceAtLeast(0)) + 1
        val nextNewline = text.indexOf('\n', last + 1)
        val lineEnd = if (nextNewline < 0) text.length else nextNewline
        return text.substring(max(lineStart, first - 12), min(lineEnd, last + 13))
    }

    private inner class Collector(private val debug: Boolean) {
        private val unique = linkedMapOf<String, PickupCodeCandidate>()
        private val decisions = mutableListOf<CandidateDiagnostic>()

        fun consider(
            match: StructuredCodeMatch,
            source: String,
            strategy: ExtractionStrategy,
            confidence: ExtractionConfidence,
            contextOverride: String? = null,
        ) {
            val target = match.targetCode
            val structure = match.fullCode
            val surroundings = contextOverride ?: context(source, match.range.first, match.range.last)
            if (unrelatedCue.containsMatchIn(surroundings) && !pickupCue.containsMatchIn(surroundings)) {
                reject(strategy, structure, "phone/order/date context")
                return
            }
            val candidate = PickupCodeCandidate(structure, target, confidence, match.shelfHint, match.formatFamily)
            val existing = unique[target]
            val reason = when {
                existing == null -> { unique[target] = candidate; "accepted" }
                existing.confidence == ExtractionConfidence.POSSIBLE && confidence == ExtractionConfidence.HIGH -> {
                    unique[target] = candidate; "upgraded to HIGH"
                }
                existing.confidence == confidence &&
                    existing.formatFamily == PickupCodeFormatFamily.NUMERIC_THREE_PART &&
                    candidate.formatFamily == PickupCodeFormatFamily.ALPHANUMERIC_THREE_PART -> {
                    unique[target] = candidate; "upgraded to complete alphanumeric shelf"
                }
                else -> "duplicate evidence merged"
            }
            record(CandidateDiagnostic(strategy, structure, true, reason, confidence,
                matchedSubstring = match.value, targetCode = target,
                shelfHint = match.shelfHint, formatFamily = match.formatFamily))
        }

        fun reject(strategy: ExtractionStrategy, structure: String, reason: String) {
            record(CandidateDiagnostic(strategy, structure, false, reason))
        }

        fun note(strategy: ExtractionStrategy, structure: String, reason: String) {
            record(CandidateDiagnostic(strategy, structure.take(80), false, reason))
        }

        private fun record(decision: CandidateDiagnostic) {
            if (debug && decisions.size < 250) decisions += decision
        }

        fun report(): PickupCodeExtractionReport = PickupCodeExtractionReport(unique.values.toList(), decisions.toList())
    }
}
