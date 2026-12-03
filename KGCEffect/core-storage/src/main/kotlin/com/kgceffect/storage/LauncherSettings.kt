package com.kgceffect.storage

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kgceffect.glass.GlassParams
import com.kgceffect.glass.GlassPreset
import com.kgceffect.glass.QualityTier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class IconStyle { Original, GlassClear, GlassTinted, GlassFrosted }

data class LauncherSettings(
    val glass: GlassParams = GlassParams(),
    val iconStyle: IconStyle = IconStyle.GlassClear,
    val gridColumns: Int = 4,
    val gridRows: Int = 5,
    /** Number of home pages the user has made (empty pages are kept until deleted). */
    val homePages: Int = 1,
    val onboardingDone: Boolean = false,
)

private val Context.settingsStore by preferencesDataStore(name = "kgc_settings")

/** All settings stay on-device in DataStore. No network, no analytics. */
class SettingsRepository(private val context: Context) {

    private object K {
        val preset = stringPreferencesKey("preset")
        val quality = stringPreferencesKey("quality")
        val blur = floatPreferencesKey("blur")
        val refraction = floatPreferencesKey("refraction")
        val tint = floatPreferencesKey("tint_strength")
        val tintColor = intPreferencesKey("tint_color")
        val corner = floatPreferencesKey("corner_dp")
        val reduceTransparency = booleanPreferencesKey("reduce_transparency")
        val motion = booleanPreferencesKey("motion")
        val iconStyle = stringPreferencesKey("icon_style")
        val cols = intPreferencesKey("grid_cols")
        val rows = intPreferencesKey("grid_rows")
        val pages = intPreferencesKey("home_pages")
        val onboarding = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<LauncherSettings> = context.settingsStore.data.map { it.toSettings() }

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        context.settingsStore.edit { prefs ->
            val next = transform(prefs.toSettings())
            prefs[K.preset] = next.glass.preset.name
            prefs[K.quality] = next.glass.quality.name
            prefs[K.blur] = next.glass.blurStrength
            prefs[K.refraction] = next.glass.refraction
            prefs[K.tint] = next.glass.tintStrength
            prefs[K.tintColor] = next.glass.tintArgb
            prefs[K.corner] = next.glass.cornerRadiusDp
            prefs[K.reduceTransparency] = next.glass.reduceTransparency
            prefs[K.motion] = next.glass.motionEnabled
            prefs[K.iconStyle] = next.iconStyle.name
            prefs[K.cols] = next.gridColumns
            prefs[K.rows] = next.gridRows
            prefs[K.pages] = next.homePages
            prefs[K.onboarding] = next.onboardingDone
        }
    }

    private fun Preferences.toSettings(): LauncherSettings {
        val d = LauncherSettings()
        val preset = enumOr(this[K.preset], d.glass.preset)
        val glass = GlassParams(
            preset = preset,
            quality = enumOr(this[K.quality], d.glass.quality),
            blurStrength = this[K.blur] ?: preset.blur,
            refraction = this[K.refraction] ?: preset.refraction,
            tintArgb = this[K.tintColor] ?: d.glass.tintArgb,
            tintStrength = this[K.tint] ?: preset.tint,
            cornerRadiusDp = this[K.corner] ?: d.glass.cornerRadiusDp,
            reduceTransparency = this[K.reduceTransparency] ?: false,
            motionEnabled = this[K.motion] ?: true,
        )
        return LauncherSettings(
            glass = glass,
            iconStyle = enumOr(this[K.iconStyle], d.iconStyle),
            gridColumns = (this[K.cols] ?: d.gridColumns).coerceIn(3, 6),
            gridRows = (this[K.rows] ?: d.gridRows).coerceIn(3, 7),
            homePages = (this[K.pages] ?: d.homePages).coerceIn(1, 10),
            onboardingDone = this[K.onboarding] ?: false,
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
}
