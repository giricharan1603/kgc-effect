package com.kgceffect.widgets

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kgceffect.glass.GlassSurface
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Ticks once a minute, and only while the app is visible (STARTED). Nothing runs in the
 * background, so there is no polling when the screen is off.
 */
@Composable
internal fun rememberMinuteClock(): State<LocalDateTime> {
    val owner = LocalLifecycleOwner.current
    return produceState(LocalDateTime.now(), owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val n = LocalDateTime.now()
                value = n
                delay(((60 - n.second) * 1000L - n.nano / 1_000_000L).coerceAtLeast(500L))
            }
        }
    }
}

fun startSafely(context: Context, intent: Intent) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Throwable) {
        // No app handles it on this device; ignore.
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClockWidget(modifier: Modifier = Modifier, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val is24 = DateFormat.is24HourFormat(context)
    val time = now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm"))
    val date = now.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
    val interaction = remember { MutableInteractionSource() }

    GlassSurface(
        modifier = modifier
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = { startSafely(context, Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
                onLongClick = onLongClick,
            )
            .semantics { contentDescription = "Clock, $time, $date" },
        cornerRadius = 28.dp,
        interactionSource = interaction,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(time, fontSize = 46.sp, fontWeight = FontWeight.Light, color = LocalContentColor.current)
            Text(date, fontSize = 15.sp, color = LocalContentColor.current.copy(alpha = 0.85f))
        }
    }
}
