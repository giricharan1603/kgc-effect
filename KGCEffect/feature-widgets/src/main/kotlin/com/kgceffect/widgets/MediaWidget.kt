package com.kgceffect.widgets

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kgceffect.glass.GlassSurface

@Composable
fun rememberMediaWatcher(): MediaWatcher {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val watcher = remember { MediaWatcher(context) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> watcher.start()
                Lifecycle.Event.ON_STOP -> watcher.stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); watcher.stop() }
    }
    return watcher
}

/** Album-art-tinted glass card with play / pause / skip. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaWidget(modifier: Modifier = Modifier, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val watcher = rememberMediaWatcher()
    val snap = watcher.snapshot
    val interaction = remember { MutableInteractionSource() }

    GlassSurface(
        modifier = modifier.combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = {},
            onLongClick = onLongClick,
        ),
        cornerRadius = 28.dp,
        tintColor = snap?.tint,
        tintStrength = if (snap?.tint != null) 0.38f else null,
    ) {
        val ink = LocalContentColor.current
        when {
            !watcher.hasAccess -> Column(
                Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "To show what's playing, Android asks for \"Notification access\". Here KGC Effect only reads the current media session (title, artist, play/pause). Nothing is saved or sent off your phone.",
                    fontSize = 11.sp, lineHeight = 15.sp, color = ink.copy(alpha = 0.85f),
                )
                Text(
                    "Open Android settings",
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink,
                    modifier = Modifier
                        .clickable(role = Role.Button) {
                            startSafely(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            snap == null -> Text("Nothing playing", fontSize = 15.sp, color = ink.copy(alpha = 0.8f))

            else -> Row(
                Modifier.fillMaxSize().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(16.dp))) {
                    snap.art?.let {
                        Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(snap.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink)
                    Text(snap.artist, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink.copy(alpha = 0.8f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        MediaButton("Previous", Glyph.Previous, ink, watcher::previous)
                        MediaButton(if (snap.playing) "Pause" else "Play", if (snap.playing) Glyph.Pause else Glyph.Play, ink, watcher::playPause)
                        MediaButton("Next", Glyph.Next, ink, watcher::next)
                    }
                }
            }
        }
    }
}

enum class Glyph { Play, Pause, Next, Previous }

@Composable
fun MediaButton(description: String, glyph: Glyph, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) { drawGlyph(glyph, color) }
    }
}

/** Tiny vector glyphs drawn directly, so the module needs no icon library. */
private fun DrawScope.drawGlyph(glyph: Glyph, color: Color) {
    val w = size.width
    val h = size.height
    when (glyph) {
        Glyph.Play -> drawPath(
            Path().apply {
                moveTo(w * 0.25f, h * 0.15f); lineTo(w * 0.25f, h * 0.85f); lineTo(w * 0.85f, h * 0.5f); close()
            },
            color,
        )
        Glyph.Pause -> {
            drawRect(color, Offset(w * 0.2f, h * 0.15f), Size(w * 0.22f, h * 0.7f))
            drawRect(color, Offset(w * 0.58f, h * 0.15f), Size(w * 0.22f, h * 0.7f))
        }
        Glyph.Next -> {
            drawPath(
                Path().apply {
                    moveTo(w * 0.15f, h * 0.2f); lineTo(w * 0.15f, h * 0.8f); lineTo(w * 0.65f, h * 0.5f); close()
                },
                color,
            )
            drawRect(color, Offset(w * 0.72f, h * 0.2f), Size(w * 0.13f, h * 0.6f))
        }
        Glyph.Previous -> {
            drawPath(
                Path().apply {
                    moveTo(w * 0.85f, h * 0.2f); lineTo(w * 0.85f, h * 0.8f); lineTo(w * 0.35f, h * 0.5f); close()
                },
                color,
            )
            drawRect(color, Offset(w * 0.15f, h * 0.2f), Size(w * 0.13f, h * 0.6f))
        }
    }
}
