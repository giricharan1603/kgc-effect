package com.kgceffect.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Draws one built-in widget by kind. Long-press is reported so the host can show its menu. */
@Composable
fun GlassWidget(kind: String, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    when (kind) {
        WidgetKind.CLOCK -> ClockWidget(modifier, onLongClick)
        WidgetKind.BATTERY -> BatteryWidget(modifier, onLongClick)
        WidgetKind.MEDIA -> MediaWidget(modifier, onLongClick)
        WidgetKind.SHORTCUTS -> ShortcutsWidget(modifier, onLongClick)
        else -> Unit
    }
}
