package com.kgceffect.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgceffect.glass.GlassPreset
import com.kgceffect.glass.GlassSurface
import kotlinx.coroutines.launch

private fun requestHomeRoleIntent(context: Context): Intent =
    if (Build.VERSION.SDK_INT >= 29) {
        (context.getSystemService(Context.ROLE_SERVICE) as RoleManager)
            .createRequestRoleIntent(RoleManager.ROLE_HOME)
    } else {
        Intent(Settings.ACTION_HOME_SETTINGS)
    }

/** 3-screen intro: what it is, "100% Offline & Private", then style + default-launcher request. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(
    currentStyle: GlassPreset,
    onPreset: (GlassPreset) -> Unit,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val pager = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Whatever the user chose, continue: the launcher works either way.
        onFinish()
    }

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 32.dp) {
                    Column(
                        Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        when (page) {
                            0 -> {
                                Title("Liquid Glass for your home screen")
                                Body("KGC Effect replaces your home screen with a glass dock, glass folders, a glass app drawer and matching icon tiles. It only changes the launcher. Other apps are never touched.")
                            }
                            1 -> {
                                Title("100% offline & private")
                                Body("This app does not have internet permission at all, so your app list, wallpaper and habits cannot leave your phone. No ads, no accounts, no tracking.")
                            }
                            else -> {
                                Title("Pick your glass")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        GlassPreset.ClearLiquid to "Clear",
                                        GlassPreset.SoftFrosted to "Frosted",
                                        GlassPreset.Tinted to "Tinted",
                                    ).forEach { (p, name) ->
                                        Text(
                                            text = name,
                                            fontWeight = if (p == currentStyle) FontWeight.Bold else FontWeight.Normal,
                                            color = LocalContentColor.current.copy(alpha = if (p == currentStyle) 1f else 0.6f),
                                            modifier = Modifier
                                                .clickable { onPreset(p) }
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                                Body("You can change this any time in Glass Studio (long-press the home screen).")
                            }
                        }
                    }
                }
            }
        }

        if (pager.currentPage < 2) {
            Button(
                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Next") }
        } else {
            Button(
                onClick = { launcher.launch(requestHomeRoleIntent(context)) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Set as default launcher") }
            TextButton(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text("Not now") }
        }
    }
}

@Composable
private fun Title(text: String) = Text(
    text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
    textAlign = TextAlign.Center, color = LocalContentColor.current,
)

@Composable
private fun Body(text: String) = Text(
    text, fontSize = 15.sp, lineHeight = 22.sp,
    textAlign = TextAlign.Center, color = LocalContentColor.current.copy(alpha = 0.85f),
)
