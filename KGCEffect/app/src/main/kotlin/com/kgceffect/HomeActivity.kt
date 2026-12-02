package com.kgceffect

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import com.kgceffect.glass.GlassWallpaper
import com.kgceffect.launcher.LauncherViewModel
import com.kgceffect.launcher.ui.HomeScreen
import com.kgceffect.overlay.OverlayController
import com.kgceffect.ui.GlassHost
import com.kgceffect.ui.GlassStudioScreen
import com.kgceffect.ui.OnboardingScreen

private enum class Screen { Home, GlassStudio }

class HomeActivity : ComponentActivity() {

    private val vm by viewModels<LauncherViewModel>()
    private val homePress = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val ui by vm.ui.collectAsState()
            val parallax = remember { mutableFloatStateOf(0.5f) }
            var wallpaperVersion by remember { mutableIntStateOf(0) }
            var screen by rememberSaveable { mutableStateOf(Screen.Home) }

            MaterialTheme(colorScheme = darkColorScheme()) {
                GlassHost(
                    glass = ui.settings.glass,
                    parallax = parallax,
                    wallpaperVersion = wallpaperVersion,
                ) { gate ->
                    Box(Modifier.fillMaxSize()) {
                        GlassWallpaper()
                        when {
                            !ui.ready -> Unit // brief: settings are being read
                            !ui.settings.onboardingDone -> OnboardingScreen(
                                currentStyle = ui.settings.glass.preset,
                                onPreset = vm::setPreset,
                                onFinish = vm::finishOnboarding,
                            )
                            screen == Screen.GlassStudio -> {
                                BackHandler { screen = Screen.Home }
                                GlassStudioScreen(
                                    vm = vm,
                                    ui = ui,
                                    shaderGate = gate,
                                    onWallpaperChanged = { wallpaperVersion++ },
                                    onClose = { screen = Screen.Home },
                                )
                            }
                            else -> HomeScreen(
                                vm = vm,
                                ui = ui,
                                parallax = parallax,
                                homePressCount = homePress.intValue,
                                onOpenGlassStudio = { screen = Screen.GlassStudio },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // If the user enabled the floating panel, make sure its service is running
        // (e.g. after a reboot or an app update). Does nothing if it is off or not permitted.
        OverlayController.ensureRunning(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home button pressed while we are already the foreground launcher.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePress.intValue++
    }
}
