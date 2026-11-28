package com.kgceffect.glass

/**
 * Caps how many surfaces may use the expensive shader at once (spec: <= 8-10).
 * Surfaces beyond the cap silently use the frosted path.
 */
class GlassBudget(val max: Int = 8) {
    private var used = 0

    @Synchronized
    fun tryAcquire(): Boolean {
        if (used >= max) return false
        used++
        return true
    }

    @Synchronized
    fun release() {
        if (used > 0) used--
    }

    @Synchronized
    fun inUse(): Int = used
}
