package com.example.parcelfinder.camera

/** 持久化白名单：只有最终聚合统计；不接受 OCR 原文、目标码或 Camera 数据。 */
data class BenchmarkHistoryEntry(
    val segmentId: String,
    val scenario: BenchmarkScenario,
    val type: BenchmarkTestType,
    val timestampEpochMs: Long,
    val durationMs: Long,
    val targetCount: Int,
    val fixtureLabelCount: Int?,
    val ocrProcessed: Long,
    val ocrRate: Double,
    val ocrP50Ms: Double?,
    val ocrP90Ms: Long?,
    val matcherP50Us: Double?,
    val matcherP90Us: Long?,
    val busyRatio: Double,
    val ocrFailures: Long,
    val uniqueTargetsFound: Int,
    val resolutionMode: String,
    /** CameraController 的零基 Tier，显示时加一。 */
    val tier: Int?,
    val analysisWidth: Int?,
    val analysisHeight: Int?,
    val cameraErrors: Long,
) {
    companion object {
        fun from(summary: BenchmarkSegmentSummary, timestampEpochMs: Long): BenchmarkHistoryEntry =
            BenchmarkHistoryEntry(
                // 不信任 summary.id 或 summary.target；ID 只由数值与固定枚举重新组成。
                segmentId = "${summary.intervalMs}-${summary.scenario.name}-${summary.startElapsedNanos}",
                scenario = summary.scenario,
                type = summary.type,
                timestampEpochMs = timestampEpochMs,
                durationMs = ((summary.endElapsedNanos - summary.startElapsedNanos).coerceAtLeast(0L)) / 1_000_000L,
                targetCount = summary.targetCount,
                fixtureLabelCount = summary.visibleLabelCount,
                ocrProcessed = summary.ocrProcessed,
                ocrRate = summary.actualOcrRate,
                ocrP50Ms = summary.ocrProcessing?.median,
                ocrP90Ms = summary.ocrProcessing?.p90,
                matcherP50Us = summary.matchingProcessingMicros?.median,
                matcherP90Us = summary.matchingProcessingMicros?.p90,
                busyRatio = summary.busyRatio,
                ocrFailures = summary.ocrFailures,
                uniqueTargetsFound = summary.uniqueTargetsFound,
                resolutionMode = summary.runtimeEnd.resolutionMode.takeIf { it == "AUTO" || it == "FORCED" } ?: "UNKNOWN",
                tier = summary.runtimeEnd.tier,
                analysisWidth = summary.runtimeEnd.actualAnalysis?.width,
                analysisHeight = summary.runtimeEnd.actualAnalysis?.height,
                cameraErrors = summary.cameraErrorEvents,
            )
    }
}

interface BenchmarkHistoryStorage {
    fun read(): String?
    fun write(serialized: String)
}

/** 仅保留最近 20 条 Stop 摘要；每次读取重新解析，因此 App 重启后仍可查看。 */
class BenchmarkResultHistory(
    private val storage: BenchmarkHistoryStorage,
    private val capacity: Int = MAX_HISTORY_ENTRIES,
) {
    init { require(capacity > 0) }

    fun recent(): List<BenchmarkHistoryEntry> = readOldestFirst().asReversed()

    fun append(summary: BenchmarkSegmentSummary, timestampEpochMs: Long): List<BenchmarkHistoryEntry> {
        val next = (readOldestFirst() + BenchmarkHistoryEntry.from(summary, timestampEpochMs)).takeLast(capacity)
        storage.write(next.joinToString("\n", transform = BenchmarkHistoryCodec::encode))
        return next.asReversed()
    }

    private fun readOldestFirst(): List<BenchmarkHistoryEntry> = storage.read()
        ?.lineSequence()
        ?.mapNotNull(BenchmarkHistoryCodec::decode)
        ?.toList()
        ?.takeLast(capacity)
        .orEmpty()

    companion object { const val MAX_HISTORY_ENTRIES = 20 }
}

/** 固定顺序版本化字段，只有数字与枚举；损坏的旧记录跳过而不影响 Camera。 */
internal object BenchmarkHistoryCodec {
    private const val VERSION = "1"
    private val safeId = Regex("[0-9]+-[A-Z0-9_]+-[0-9]+")

    fun encode(entry: BenchmarkHistoryEntry): String = listOf(
        VERSION, entry.segmentId, entry.scenario.name, entry.type.name,
        entry.timestampEpochMs, entry.durationMs, entry.targetCount, entry.fixtureLabelCount ?: "-",
        entry.ocrProcessed, entry.ocrRate, entry.ocrP50Ms ?: "-", entry.ocrP90Ms ?: "-",
        entry.matcherP50Us ?: "-", entry.matcherP90Us ?: "-", entry.busyRatio,
        entry.ocrFailures, entry.uniqueTargetsFound, entry.resolutionMode, entry.tier ?: "-",
        entry.analysisWidth ?: "-", entry.analysisHeight ?: "-", entry.cameraErrors,
    ).joinToString("|")

    fun decode(line: String): BenchmarkHistoryEntry? = runCatching {
        val fields = line.split('|')
        if (fields.size != 22 || fields[0] != VERSION || !safeId.matches(fields[1])) return null
        val mode = fields[17].takeIf { it == "AUTO" || it == "FORCED" || it == "UNKNOWN" } ?: return null
        BenchmarkHistoryEntry(
            segmentId = fields[1],
            scenario = BenchmarkScenario.valueOf(fields[2]),
            type = BenchmarkTestType.valueOf(fields[3]),
            timestampEpochMs = fields[4].toLong(),
            durationMs = fields[5].toLong(),
            targetCount = fields[6].toInt(),
            fixtureLabelCount = fields[7].optionalInt(),
            ocrProcessed = fields[8].toLong(),
            ocrRate = fields[9].toDouble(),
            ocrP50Ms = fields[10].optionalDouble(),
            ocrP90Ms = fields[11].optionalLong(),
            matcherP50Us = fields[12].optionalDouble(),
            matcherP90Us = fields[13].optionalLong(),
            busyRatio = fields[14].toDouble(),
            ocrFailures = fields[15].toLong(),
            uniqueTargetsFound = fields[16].toInt(),
            resolutionMode = mode,
            tier = fields[18].optionalInt(),
            analysisWidth = fields[19].optionalInt(),
            analysisHeight = fields[20].optionalInt(),
            cameraErrors = fields[21].toLong(),
        )
    }.getOrNull()

    private fun String.optionalInt(): Int? = if (this == "-") null else toInt()
    private fun String.optionalLong(): Long? = if (this == "-") null else toLong()
    private fun String.optionalDouble(): Double? = if (this == "-") null else toDouble()
}
