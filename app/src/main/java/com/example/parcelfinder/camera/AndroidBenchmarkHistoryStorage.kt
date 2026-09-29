package com.example.parcelfinder.camera

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log

/** App 私有 Debug 统计摘要；不写文件、OCR 文本或相机图片。 */
class AndroidBenchmarkHistoryStorage(context: Context) : BenchmarkHistoryStorage {
    private val preferences = context.getSharedPreferences("benchmark_result_history_debug", Context.MODE_PRIVATE)

    override fun read(): String? = preferences.getString(KEY, null)

    @SuppressLint("UseKtx") // 需要检查同步 commit() 的返回值；KTX edit() 不返回提交结果。
    override fun write(serialized: String) {
        // Stop 时最多 20 个小型摘要，使用同步提交确保进程随即结束也能恢复。
        if (!preferences.edit().putString(KEY, serialized).commit()) {
            Log.w("ParcelBenchmark", "Result History write failed")
        }
    }

    private companion object { const val KEY = "aggregate_results_v1" }
}
