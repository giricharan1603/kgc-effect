package com.kgceffect.widgets

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kgceffect.glass.GlassSurface

internal data class BatteryInfo(val percent: Int, val charging: Boolean)

private fun parse(i: Intent?): BatteryInfo {
    if (i == null) return BatteryInfo(0, false)
    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    return BatteryInfo(if (level < 0) 0 else (level * 100 / scale).coerceIn(0, 100), charging)
}

/** Battery state, listened to only while the app is visible. */
@Composable
internal fun rememberBatteryInfo(): BatteryInfo {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val filter = remember { IntentFilter(Intent.ACTION_BATTERY_CHANGED) }
    var info by remember { mutableStateOf(parse(context.registerReceiver(null, filter))) }

    DisposableEffect(owner) {
        var registered = false
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { info = parse(i) }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!registered) {
                    info = parse(context.registerReceiver(receiver, filter))
                    registered = true
                }
                Lifecycle.Event.ON_STOP -> if (registered) {
                    context.unregisterReceiver(receiver)
                    registered = false
                }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            if (registered) context.unregisterReceiver(receiver)
        }
    }
    return info
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BatteryWidget(modifier: Modifier = Modifier, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val battery = rememberBatteryInfo()
    val interaction = remember { MutableInteractionSource() }
    val state = if (battery.charging) "charging" else "not charging"

    GlassSurface(
        modifier = modifier
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = { startSafely(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) },
                onLongClick = onLongClick,
            )
            .semantics { contentDescription = "Battery ${battery.percent} percent, $state" },
        cornerRadius = 28.dp,
        interactionSource = interaction,
    ) {
        // Read inside the glass content so we get the readability engine's ink, not the default.
        val ink = LocalContentColor.current
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(70.dp)) {
                    val stroke = 7.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(inset, inset)
                    drawArc(
                        color = ink.copy(alpha = 0.25f), startAngle = 0f, sweepAngle = 360f, useCenter = false,
                        topLeft = topLeft, size = arcSize, style = Stroke(stroke),
                    )
                    drawArc(
                        color = ink, startAngle = -90f, sweepAngle = 360f * battery.percent / 100f, useCenter = false,
                        topLeft = topLeft, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
                Text("${battery.percent}", fontSize = 20.sp, fontWeight = FontWeight.Medium, color = ink)
            }
            Text(
                if (battery.charging) "Charging" else "Battery",
                fontSize = 12.sp, color = ink.copy(alpha = 0.8f),
            )
        }
    }
}
