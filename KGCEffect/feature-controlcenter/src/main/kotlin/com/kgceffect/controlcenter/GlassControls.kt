package com.kgceffect.controlcenter

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgceffect.glass.GlassRole
import com.kgceffect.glass.GlassSurface
import kotlin.math.cos
import kotlin.math.sin

/** A small glass toggle: label, optional state line, brighter tint when [active]. */
@Composable
internal fun ControlTile(
    label: String,
    modifier: Modifier = Modifier,
    state: String? = null,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    GlassSurface(
        modifier = modifier
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (state != null) stateDescription = state
            },
        role = GlassRole.Tile,
        cornerRadius = 24.dp,
        tintStrength = if (active) 0.55f else 0.12f,
        interactionSource = interaction,
    ) {
        val ink = LocalContentColor.current
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 13.sp, maxLines = 1, color = ink)
            if (state != null) Text(state, fontSize = 11.sp, maxLines = 1, color = ink.copy(alpha = 0.75f))
        }
    }
}

enum class SliderGlyph { Sun, Speaker }

/**
 * Tall glass slider (brightness / volume). The fill rises from the bottom.
 * If [onLockedClick] is set the slider is read-only and a tap runs it instead (used to ask
 * for the "Modify system settings" permission before brightness can be changed).
 */
@Composable
internal fun VerticalGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    glyph: SliderGlyph,
    description: String,
    modifier: Modifier = Modifier,
    onLockedClick: (() -> Unit)? = null,
) {
    GlassSurface(
        modifier = modifier.semantics {
            contentDescription = "$description, ${(value * 100).toInt()} percent"
        },
        role = GlassRole.Tile,
        cornerRadius = 30.dp,
        tintStrength = 0.10f,
    ) {
        val ink = LocalContentColor.current
        val onFill = if (ink.luminance() > 0.5f) Color(0xFF16181D) else Color.White
        val locked = onLockedClick != null

        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(30.dp))
                .pointerInput(locked) {
                    detectTapGestures { o ->
                        if (locked) onLockedClick?.invoke() else onValueChange(sliderFraction(o.y, size.height.toFloat()))
                    }
                }
                .pointerInput(locked) {
                    if (!locked) {
                        detectVerticalDragGestures(
                            onDragStart = { o -> onValueChange(sliderFraction(o.y, size.height.toFloat())) },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                onValueChange(sliderFraction(change.position.y, size.height.toFloat()))
                            },
                        )
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(value.coerceIn(0f, 1f))
                    .background(ink.copy(alpha = if (locked) 0.35f else 0.9f)),
            )
            Canvas(Modifier.padding(bottom = 18.dp).size(26.dp)) {
                drawSliderGlyph(glyph, if (value > 0.14f && !locked) onFill else ink)
            }
        }
    }
}

private fun DrawScope.drawSliderGlyph(glyph: SliderGlyph, color: Color) {
    val w = size.width
    val h = size.height
    when (glyph) {
        SliderGlyph.Sun -> {
            drawCircle(color, radius = w * 0.2f, center = center)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val inner = w * 0.33f
                val outer = w * 0.48f
                drawLine(
                    color,
                    Offset(center.x + (cos(a) * inner).toFloat(), center.y + (sin(a) * inner).toFloat()),
                    Offset(center.x + (cos(a) * outer).toFloat(), center.y + (sin(a) * outer).toFloat()),
                    strokeWidth = w * 0.08f, cap = StrokeCap.Round,
                )
            }
        }
        SliderGlyph.Speaker -> {
            drawPath(
                Path().apply {
                    moveTo(w * 0.10f, h * 0.38f); lineTo(w * 0.30f, h * 0.38f); lineTo(w * 0.52f, h * 0.18f)
                    lineTo(w * 0.52f, h * 0.82f); lineTo(w * 0.30f, h * 0.62f); lineTo(w * 0.10f, h * 0.62f); close()
                },
                color,
            )
            drawArc(
                color, startAngle = -50f, sweepAngle = 100f, useCenter = false,
                topLeft = Offset(w * 0.40f, h * 0.28f), size = androidx.compose.ui.geometry.Size(w * 0.44f, h * 0.44f),
                style = Stroke(w * 0.08f, cap = StrokeCap.Round),
            )
        }
    }
}
