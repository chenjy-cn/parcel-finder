package com.example.parcelfinder.ui.photo

/** 控制 BitmapFactory 解码尺寸；采样级别只取 2 的幂以兼容旧 Android 解码器。 */
internal object PhotoDecodePolicy {
    private const val MAX_DIMENSION = 4_608
    private const val MAX_PIXELS = 13_000_000L

    fun sampleSize(width: Int, height: Int): Int {
        require(width > 0 && height > 0)
        var sample = 1
        while (width / sample > MAX_DIMENSION ||
            height / sample > MAX_DIMENSION ||
            (width / sample).toLong() * (height / sample) > MAX_PIXELS
        ) {
            sample *= 2
        }
        return sample
    }
}
