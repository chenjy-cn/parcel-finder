package com.example.parcelfinder.ui.photo

/** 新选择或页面销毁后，旧 decode/OCR 回调不得更新 UI。只在主线程上访问。 */
class PhotoSearchRequestGate {
    private var generation = 0L

    fun begin(): Long = ++generation
    fun isCurrent(requestId: Long): Boolean = requestId == generation
    fun invalidate() { generation++ }
}
