package com.kgceffect.glass

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/**
 * The one glass primitive used by every launcher surface.
 *
 * Tier selection, shader budget, readability (ink + scrim), press feedback and the
 * shader fail-safe are all handled here, so callers just write content.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    role: GlassRole = GlassRole.Panel,
    cornerRadius: Dp? = null,
    tintStrength: Float? = null,
    tintColor: Int? = null,
    interactionSource: InteractionSource? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val env = LocalGlassEnvironment.current
    val params = env?.params ?: GlassParams()
    val density = LocalDensity.current
    val radiusPx = with(density) { (cornerRadius ?: params.cornerRadiusDp.dp).toPx() }
    val strokePx = with(density) { 1.25.dp.toPx() }
    val backdrop = env?.backdrop

    // Keyed on the (stable) budget, not on env, so slider changes don't churn the budget.
    val slot = remember(env?.budget, role) { BudgetSlot(env?.budget, role == GlassRole.Panel) }

    val decision = if (env == null || backdrop == null) {
        TierDecision(GlassTier.Flat, false)
    } else {
        GlassTierResolver.resolve(
            sdkInt = env.sdkInt,
            params = params,
            powerSave = env.powerSave,
            shaderDisabled = env.shaderGate.disabled,
            budgetGranted = slot.granted,
            role = role,
        )
    }
    val tintAlpha = tintStrength ?: params.tintStrength
    val tintArgb = tintColor ?: params.tintArgb

    val painter = remember { GlassPainter() }
    val scope = rememberCoroutineScope()
    val memo = remember { SampleMemo() }
    var windowPos by remember { mutableStateOf(Offset.Zero) }
    var readability by remember {
        mutableStateOf(ContrastMath.Readability(ContrastMath.INK_LIGHT, 0, 0f, 21f))
    }

    val pressedState = interactionSource?.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressedState?.value == true && env?.reduceMotion != true) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "glassPress",
    )

    fun resample(pos: Offset, w: Int, h: Int) {
        val bd = backdrop ?: return
        val par = env?.parallaxPx?.invoke() ?: 0f
        val avg = bd.averageColor(pos.x + par, pos.y, pos.x + par + w, pos.y + h)
        val flat = decision.tier == GlassTier.Flat
        val bg = if (flat) ContrastMath.blend(tintArgb, avg, 0.45f) else avg
        memo.flatFill = bg
        val r = ContrastMath.resolve(
            backdropAvg = bg,
            tintArgb = tintArgb,
            tintAlpha = if (flat) 0f else tintAlpha,
            previousInk = readability.inkArgb,
        )
        if (r.inkArgb != readability.inkArgb || abs(r.scrimAlpha - readability.scrimAlpha) > 0.04f) {
            readability = r
        }
    }

    val highlightBase = when (params.preset) {
        GlassPreset.ClearLiquid -> 1.0f
        GlassPreset.SoftFrosted -> 0.6f
        GlassPreset.Tinted -> 0.85f
    }

    Box(
        modifier
            .graphicsLayer {
                val sc = 1f - 0.04f * press
                scaleX = sc
                scaleY = sc
            }
            .onGloballyPositioned { c ->
                val p = c.positionInWindow()
                windowPos = p
                val w = c.size.width
                val h = c.size.height
                val par = env?.parallaxPx?.invoke() ?: 0f
                if (memo.shouldResample(p.x + par, p.y, w, h)) resample(p, w, h)
            }
            .drawBehind {
                val bd = env?.backdrop
                val r = readability
                val light = env?.lightDir?.invoke() ?: GlassEnvironment.DEFAULT_LIGHT
                val par = env?.parallaxPx?.invoke() ?: 0f
                val spec = GlassDrawSpec(
                    originX = windowPos.x + par,
                    originY = windowPos.y,
                    width = size.width,
                    height = size.height,
                    radius = radiusPx.coerceAtMost(min(size.width, size.height) / 2f),
                    strokePx = strokePx,
                    refraction = params.refraction,
                    dispersion = if (decision.dispersion) 1f else 0f,
                    blurMix = params.blurStrength.coerceIn(0f, 1f),
                    tintArgb = tintArgb,
                    tintAlpha = tintAlpha,
                    scrimArgb = r.scrimArgb,
                    scrimAlpha = r.scrimAlpha,
                    lightX = light.x,
                    lightY = light.y,
                    highlight = highlightBase * (1f + 0.8f * press),
                    flatFill = memo.flatFill,
                )
                drawIntoCanvas { canvas ->
                    val nc = canvas.nativeCanvas
                    when {
                        env?.overlayMode == true -> painter.drawOverlay(nc, spec)
                        bd == null || decision.tier == GlassTier.Flat -> painter.drawFlat(nc, spec)
                        decision.tier == GlassTier.Frosted -> painter.drawFrosted(nc, bd, spec)
                        else -> if (!painter.drawLiquid(nc, bd, spec)) {
                            painter.drawFrosted(nc, bd, spec)
                            scope.launch { env?.shaderGate?.markFailed() }
                        }
                    }
                }
            },
        contentAlignment = contentAlignment,
    ) {
        val ink = Color(readability.inkArgb)
        CompositionLocalProvider(
            LocalGlassInk provides ink,
            LocalContentColor provides ink,
        ) {
            content()
        }
    }

    // Re-evaluate readability when look settings or the backdrop change (not only on movement).
    LaunchedEffect(env?.params, backdrop, decision.tier, tintArgb, tintAlpha) {
        if (memo.w > 0) resample(windowPos, memo.w, memo.h)
    }

    // Shader fail-safe trial bookkeeping (see ShaderGate).
    SideEffect {
        if (decision.tier == GlassTier.Liquid) env?.shaderGate?.beginTrial()
    }
    LaunchedEffect(decision.tier) {
        if (decision.tier == GlassTier.Liquid) {
            delay(2500)
            env?.shaderGate?.markHealthy()
        }
    }
}

/** Reserves one liquid-shader slot for as long as the surface is in composition. */
private class BudgetSlot(private val budget: GlassBudget?, wanted: Boolean) : RememberObserver {
    val granted: Boolean = wanted && budget?.tryAcquire() == true
    override fun onRemembered() = Unit
    override fun onForgotten() {
        if (granted) budget?.release()
    }
    override fun onAbandoned() {
        if (granted) budget?.release()
    }
}

/** Throttles contrast sampling: only re-sample after the surface moved/resized noticeably. */
private class SampleMemo {
    var x = -1e6f
    var y = -1e6f
    var w = 0
    var h = 0
    var flatFill: Int = 0xFF2A2D35.toInt()

    fun shouldResample(nx: Float, ny: Float, nw: Int, nh: Int): Boolean {
        if (nw == w && nh == h && abs(nx - x) < 8f && abs(ny - y) < 8f) return false
        x = nx
        y = ny
        w = nw
        h = nh
        return true
    }
}
