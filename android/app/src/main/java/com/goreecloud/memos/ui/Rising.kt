package com.goreecloud.memos.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * A sheet above another app or the home screen, which stays visible behind it. [floating] keeps it clear of the edges.
 * A tap beside it, the back action and a pull downwards all do [onLeave].
 */
@Composable
fun Rising(name: String, background: Color, floating: Boolean, onLeave: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val here = remember { MutableTransitionState(false).apply { targetState = true } }
    var pulled by remember { mutableFloatStateOf(0f) }
    val far = with(LocalDensity.current) { 110.dp.toPx() }
    BackHandler(onBack = onLeave)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(here, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0x66141105)).clickable(remember { MutableInteractionSource() }, null, onClick = onLeave).semantics { contentDescription = "Close" })
        }
        AnimatedVisibility(here, Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp), enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) {
            val shape = if (floating) RoundedCornerShape(32.dp) else RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
            Column(
                Modifier.statusBarsPadding().padding(top = 12.dp).then(if (floating) Modifier.navigationBarsPadding().imePadding().padding(12.dp) else Modifier)
                    .offset { IntOffset(0, pulled.roundToInt()) }.fillMaxWidth().clip(shape).background(background)
                    // A tap on the sheet itself does not go through to what is behind it.
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .semantics { paneTitle = name }
                    .draggable(rememberDraggableState { pulled = (pulled + it).coerceAtLeast(0f) }, Orientation.Vertical, onDragStopped = { if (pulled > far) onLeave() else pulled = 0f })
                    .then(if (floating) Modifier else Modifier.navigationBarsPadding().imePadding()),
            ) {
                if (!floating) Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 18.dp).size(38.dp, 4.5.dp).background(colors.soft.copy(alpha = .45f), CircleShape))
                content()
            }
        }
    }
}
