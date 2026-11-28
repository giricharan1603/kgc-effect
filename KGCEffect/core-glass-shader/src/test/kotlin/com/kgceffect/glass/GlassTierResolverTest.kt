package com.kgceffect.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTierResolverTest {

    private fun resolve(
        sdk: Int = 34,
        params: GlassParams = GlassParams(),
        powerSave: Boolean = false,
        shaderDisabled: Boolean = false,
        budget: Boolean = true,
        role: GlassRole = GlassRole.Panel,
    ) = GlassTierResolver.resolve(sdk, params, powerSave, shaderDisabled, budget, role)

    @Test
    fun highTierOnApi33UsesLiquidWithDispersion() {
        val d = resolve()
        assertEquals(GlassTier.Liquid, d.tier)
        assertTrue(d.dispersion)
    }

    @Test
    fun balancedTierHasNoDispersion() {
        val d = resolve(params = GlassParams(quality = QualityTier.Balanced))
        assertEquals(GlassTier.Liquid, d.tier)
        assertFalse(d.dispersion)
    }

    @Test
    fun apiBelow33FallsBackToFrosted() {
        assertEquals(GlassTier.Frosted, resolve(sdk = 32).tier)
        assertEquals(GlassTier.Frosted, resolve(sdk = 28).tier)
    }

    @Test
    fun reduceTransparencyIsAlwaysFlat() {
        assertEquals(GlassTier.Flat, resolve(params = GlassParams(reduceTransparency = true)).tier)
    }

    @Test
    fun batterySaverAndPowerSaveUseFrosted() {
        assertEquals(GlassTier.Frosted, resolve(params = GlassParams(quality = QualityTier.BatterySaver)).tier)
        assertEquals(GlassTier.Frosted, resolve(powerSave = true).tier)
    }

    @Test
    fun disabledShaderOrNoBudgetFallsBack() {
        assertEquals(GlassTier.Frosted, resolve(shaderDisabled = true).tier)
        assertEquals(GlassTier.Frosted, resolve(budget = false).tier)
    }

    @Test
    fun tilesNeverUseTheShader() {
        assertEquals(GlassTier.Frosted, resolve(role = GlassRole.Tile).tier)
    }

    @Test
    fun budgetCapsLiquidSurfaces() {
        val b = GlassBudget(max = 2)
        assertTrue(b.tryAcquire())
        assertTrue(b.tryAcquire())
        assertFalse(b.tryAcquire())
        b.release()
        assertTrue(b.tryAcquire())
    }
}
