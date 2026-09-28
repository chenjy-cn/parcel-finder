package com.example.parcelfinder.camera

import java.util.concurrent.atomic.AtomicBoolean

/** ImageAnalysis 即使升至高分辨率也只能有一个在途 OCR Task。 */
class SingleOcrTaskGate {
    private val busy = AtomicBoolean(false)

    fun isBusy(): Boolean = busy.get()

    fun tryBegin(): Boolean = busy.compareAndSet(false, true)

    fun end() {
        busy.set(false)
    }
}
