package com.kgceffect.glass

/** Pure decision logic for which render path a surface uses. Unit-tested. */
object GlassTierResolver {

    const val MIN_SDK_SHADER = 33

    fun resolve(
        sdkInt: Int,
        params: GlassParams,
        powerSave: Boolean,
        shaderDisabled: Boolean,
        budgetGranted: Boolean,
        role: GlassRole,
    ): TierDecision {
        if (params.reduceTransparency) return TierDecision(GlassTier.Flat, false)
        if (role == GlassRole.Tile) return TierDecision(GlassTier.Frosted, false)
        if (params.quality == QualityTier.BatterySaver || powerSave) {
            return TierDecision(GlassTier.Frosted, false)
        }
        if (sdkInt < MIN_SDK_SHADER || shaderDisabled || !budgetGranted) {
            return TierDecision(GlassTier.Frosted, false)
        }
        return TierDecision(GlassTier.Liquid, dispersion = params.quality == QualityTier.High)
    }
}
