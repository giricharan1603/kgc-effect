package com.kgceffect.glass

/** Look presets. Values are the slider defaults applied when the user picks a preset. */
enum class GlassPreset(val blur: Float, val refraction: Float, val tint: Float) {
    ClearLiquid(blur = 0.25f, refraction = 0.70f, tint = 0.06f),
    SoftFrosted(blur = 0.90f, refraction = 0.20f, tint = 0.16f),
    Tinted(blur = 0.50f, refraction = 0.50f, tint = 0.32f),
}

enum class QualityTier { High, Balanced, BatterySaver }

/** How a surface is actually drawn after tier resolution. */
enum class GlassTier { Liquid, Frosted, Flat }

/**
 * Panel = large, prominent surface (dock, drawer, search pill, menus). Eligible for the AGSL
 * refraction shader, limited by [GlassBudget].
 * Tile = small repeated surface (icon tiles). Always the cheap frosted path.
 */
enum class GlassRole { Panel, Tile }

data class GlassParams(
    val preset: GlassPreset = GlassPreset.ClearLiquid,
    val quality: QualityTier = QualityTier.High,
    val blurStrength: Float = GlassPreset.ClearLiquid.blur,
    val refraction: Float = GlassPreset.ClearLiquid.refraction,
    val tintArgb: Int = 0xFFFFFFFF.toInt(),
    val tintStrength: Float = GlassPreset.ClearLiquid.tint,
    val cornerRadiusDp: Float = 28f,
    val reduceTransparency: Boolean = false,
    val motionEnabled: Boolean = true,
) {
    fun withPreset(p: GlassPreset): GlassParams =
        copy(preset = p, blurStrength = p.blur, refraction = p.refraction, tintStrength = p.tint)
}

data class TierDecision(val tier: GlassTier, val dispersion: Boolean)
