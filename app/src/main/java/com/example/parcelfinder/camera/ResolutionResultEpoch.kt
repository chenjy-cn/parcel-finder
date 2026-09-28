package com.example.parcelfinder.camera

import java.util.concurrent.atomic.AtomicLong

/** Rebind 后旧 Analysis Frame 的异步 OCR 回调不得进入新坐标系。 */
class ResolutionResultEpoch {
    private val generation = AtomicLong(0)

    fun current(): Long = generation.get()

    fun invalidate() {
        generation.incrementAndGet()
    }

    fun isCurrent(frameGeneration: Long): Boolean = frameGeneration == generation.get()
}
