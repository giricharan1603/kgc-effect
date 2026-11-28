package com.kgceffect.launcher.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgceffect.glass.GlassRole
import com.kgceffect.glass.GlassSurface
import com.kgceffect.launcher.AppInfo
import com.kgceffect.launcher.AppRepository
import com.kgceffect.storage.IconStyle
import kotlinx.coroutines.launch

private fun letterOf(label: String): Char {
    val c = label.firstOrNull()?.uppercaseChar() ?: '#'
    return if (c in 'A'..'Z') c else '#'
}

/** Glass app drawer: local search (never leaves the device) and an A-Z fast scroller. */
@Composable
fun AppDrawer(
    apps: List<AppInfo>,
    repo: AppRepository,
    iconStyle: IconStyle,
    columns: Int,
    focusSearch: Boolean,
    onLaunch: (AppInfo) -> Unit,
    onLongPress: (AppInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim()
        if (q.isEmpty()) apps else apps.filter { it.label.contains(q, ignoreCase = true) }
    }
    val gridState = rememberLazyGridState()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(focusSearch) { if (focusSearch) focus.requestFocus() }

    GlassSurface(modifier = modifier, role = GlassRole.Panel, cornerRadius = 32.dp) {
        Column(Modifier.fillMaxSize().padding(top = 14.dp)) {
            Row(
                Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = LocalContentColor.current)
                Box(Modifier.padding(start = 10.dp).weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Search apps", color = LocalContentColor.current.copy(alpha = 0.6f), fontSize = 16.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = LocalContentColor.current, fontSize = 16.sp),
                        cursorBrush = SolidColor(LocalContentColor.current),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            filtered.singleOrNull()?.let(onLaunch)
                            focusManager.clearFocus()
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus)
                            .semantics { contentDescription = "Search apps" },
                    )
                }
            }

            Row(Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 8.dp, end = 4.dp, top = 12.dp, bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(filtered, key = { "${it.key}#${it.userSerial}" }) { app ->
                        AppIcon(
                            app = app, repo = repo, style = iconStyle,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onLaunch(app) },
                            onLongClick = { onLongPress(app) },
                        )
                    }
                }
                if (query.isEmpty() && filtered.size > 12) {
                    FastScroller(
                        letters = remember(filtered) { filtered.map { letterOf(it.label) }.distinct() },
                        firstIndexOf = { l -> filtered.indexOfFirst { letterOf(it.label) == l } },
                        onJump = { idx -> gridState.requestScrollToItem(idx) },
                        modifier = Modifier.width(26.dp).fillMaxHeight().padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FastScroller(
    letters: List<Char>,
    firstIndexOf: (Char) -> Int,
    onJump: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var heightPx by remember { mutableStateOf(1) }
    var active by remember { mutableStateOf<Char?>(null) }
    val scope = rememberCoroutineScope()

    fun select(y: Float) {
        if (letters.isEmpty()) return
        val i = ((y / heightPx) * letters.size).toInt().coerceIn(0, letters.lastIndex)
        val l = letters[i]
        if (l != active) {
            active = l
            scope.launch { onJump(firstIndexOf(l).coerceAtLeast(0)) }
        }
    }

    Column(
        modifier
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .pointerInput(letters) {
                detectDragGestures(
                    onDragStart = { select(it.y) },
                    onDragEnd = { active = null },
                    onDragCancel = { active = null },
                    onDrag = { change, _ -> change.consume(); select(change.position.y) },
                )
            }
            .pointerInput(letters) { detectTapGestures { select(it.y) } }
            .semantics { contentDescription = "Alphabet scroller" },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach { l ->
            Text(
                text = l.toString(),
                fontSize = 10.sp,
                color = LocalContentColor.current.copy(alpha = if (l == active) 1f else 0.7f),
            )
        }
    }
}
