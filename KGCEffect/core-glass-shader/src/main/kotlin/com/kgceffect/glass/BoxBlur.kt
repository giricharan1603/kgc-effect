package com.kgceffect.glass

/** Separable box blur on packed opaque ARGB pixels. Pure JVM so it can be unit-tested. */
internal object BoxBlur {

    fun blur(px: IntArray, w: Int, h: Int, radius: Int, passes: Int) {
        if (radius <= 0 || w <= 0 || h <= 0) return
        val tmp = IntArray(px.size)
        repeat(passes) {
            pass(px, tmp, w, h, radius, horizontal = true)
            pass(tmp, px, w, h, radius, horizontal = false)
        }
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val div = 2 * r + 1
        for (line in 0 until lines) {
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in -r..r) {
                val i = k.coerceIn(0, len - 1)
                val c = src[if (horizontal) line * w + i else i * w + line]
                sr += (c shr 16) and 0xFF
                sg += (c shr 8) and 0xFF
                sb += c and 0xFF
            }
            for (i in 0 until len) {
                val outIdx = if (horizontal) line * w + i else i * w + line
                dst[outIdx] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val addI = (i + r + 1).coerceAtMost(len - 1)
                val remI = (i - r).coerceAtLeast(0)
                val add = src[if (horizontal) line * w + addI else addI * w + line]
                val rem = src[if (horizontal) line * w + remI else remI * w + line]
                sr += ((add shr 16) and 0xFF) - ((rem shr 16) and 0xFF)
                sg += ((add shr 8) and 0xFF) - ((rem shr 8) and 0xFF)
                sb += (add and 0xFF) - (rem and 0xFF)
            }
        }
    }
}
