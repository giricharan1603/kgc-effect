package com.kgceffect.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgceffect.glass.GlassRole
import com.kgceffect.glass.GlassSurface
import com.kgceffect.launcher.AppInfo
import com.kgceffect.launcher.AppRepository
import com.kgceffect.storage.IconStyle

private val LabelStyle = TextStyle(
    color = Color.White,
    fontSize = 11.sp,
    textAlign = TextAlign.Center,
    shadow = Shadow(Color(0xAA000000), blurRadius = 6f),
)

/**
 * App icon, optionally wrapped in a glass tile so mismatched icons look consistent.
 * Tapping triggers the glass press feedback and a light haptic tick on long-press.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: AppInfo,
    repo: AppRepository,
    style: IconStyle,
    modifier: Modifier = Modifier,
    iconSize: Dp = 56.dp,
    showLabel: Boolean = true,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val px = with(density) { iconSize.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, app.key, app.userSerial, px) {
        value = repo.icon(app, px)
    }
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }

    Column(
        modifier
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick?.let { lc ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        lc()
                    }
                },
            )
            .semantics { contentDescription = app.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val image: @Composable () -> Unit = {
            bitmap?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier = Modifier.size(if (style == IconStyle.Original) iconSize else iconSize * 0.72f),
                )
            }
        }
        if (style == IconStyle.Original) {
            Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) { image() }
        } else {
            GlassSurface(
                modifier = Modifier.size(iconSize),
                role = GlassRole.Tile,
                cornerRadius = iconSize * 0.30f,
                tintStrength = when (style) {
                    IconStyle.GlassClear -> 0.07f
                    IconStyle.GlassTinted -> 0.30f
                    else -> 0.18f
                },
                interactionSource = interaction,
            ) { image() }
        }
        if (showLabel) {
            Text(
                text = app.label,
                style = LabelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
            )
        }
    }
}
