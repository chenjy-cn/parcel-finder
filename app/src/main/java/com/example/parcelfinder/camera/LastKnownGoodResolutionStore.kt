package com.example.parcelfinder.camera

import android.content.Context

/** 仅保存 Camera ID + 已验证的 YUV 尺寸提示；每次使用前仍重新查询设备能力。 */
class LastKnownGoodResolutionStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "analysis_resolution_hints",
        Context.MODE_PRIVATE,
    )

    fun initialTier(
        cameraId: String,
        candidates: List<AnalysisDimensions>,
        nowWallMs: Long,
    ): Int {
        val prefix = keyPrefix(cameraId)
        val saved = AnalysisDimensions(
            width = preferences.getInt("${prefix}_width", 0),
            height = preferences.getInt("${prefix}_height", 0),
        )
        val lastProbe = preferences.getLong("${prefix}_probe_wall_ms", 0L)
        val decision = ResolutionStartPolicy.choose(candidates, saved, lastProbe, nowWallMs)
        if (decision.probingHigherTier) {
            preferences.edit().putLong("${prefix}_probe_wall_ms", nowWallMs).apply()
        }
        return decision.tier
    }

    fun recordStable(cameraId: String, actual: AnalysisDimensions) {
        val prefix = keyPrefix(cameraId)
        val changed = preferences.getInt("${prefix}_width", 0) != actual.width ||
            preferences.getInt("${prefix}_height", 0) != actual.height
        val editor = preferences.edit()
            .putInt("${prefix}_width", actual.width)
            .putInt("${prefix}_height", actual.height)
        if (changed) editor.putLong("${prefix}_probe_wall_ms", System.currentTimeMillis())
        editor.apply()
    }

    private fun keyPrefix(cameraId: String): String = "camera_${cameraId}"

}
