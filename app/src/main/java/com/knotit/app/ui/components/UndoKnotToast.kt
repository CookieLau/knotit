package com.knotit.app.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotTheme

enum class KnotToastMode {
    TIE,
    UNTIE,
}

@Immutable
data class KnotToastState(
    val id: String,
    val eventName: String,
    val mode: KnotToastMode,
    val accentColor: Color? = null,
    val durationMs: Long = 3000L,
    val expiresAtElapsedMs: Long = SystemClock.elapsedRealtime() + durationMs,
)

/**
 * Floating Xuan-paper / Sandalwood toast with a smooth 3000ms linear-shrinking hemp-thread
 * countdown bar at the bottom (DESIGN_SYSTEM.md §6.1).
 *
 * - Tie mode: `已系上一结 · {name}` + `补充细节` + `撤销`
 * - Untie mode: `已解开一结 · {name}` + `撤销`
 */
@Composable
fun UndoKnotToast(
    state: KnotToastState?,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onAddDetails: (() -> Unit)? = null,
    durationMs: Int = 3000,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val progress = remember(state?.id) { Animatable(1f) }
    var lastRenderedState by remember { mutableStateOf(state) }
    if (state != null) {
        lastRenderedState = state
    }

    LaunchedEffect(state?.id) {
        if (state != null) {
            val totalMs = state.durationMs.coerceAtLeast(1L)
            val remainingMs = (state.expiresAtElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            if (remainingMs <= 0L) {
                progress.snapTo(0f)
                currentOnDismiss()
            } else {
                val startFraction = (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                progress.snapTo(startFraction)
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = remainingMs.toInt(), easing = LinearEasing),
                )
                currentOnDismiss()
            }
        }
    }

    AnimatedVisibility(
        visible = state != null,
        modifier = modifier,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(180)),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(160)),
    ) {
        val activeState = lastRenderedState ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(16.dp)
        val messageText = when (activeState.mode) {
            KnotToastMode.TIE -> "已系上一结 · ${activeState.eventName}"
            KnotToastMode.UNTIE -> "已解开一结 · ${activeState.eventName}"
        }
        val threadColor = activeState.accentColor ?: colors.ropeBase

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .shadow(
                    elevation = if (colors.isDark) 8.dp else 6.dp,
                    shape = shape,
                    ambientColor = colors.textPrimary.copy(alpha = 0.08f),
                    spotColor = colors.textPrimary.copy(alpha = 0.10f),
                )
                .clip(shape)
                .background(colors.surfaceSheet)
                .border(width = 0.5.dp, color = colors.cardHairline, shape = shape),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = messageText,
                    style = typography.body,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Spacer(modifier = Modifier.width(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (activeState.mode == KnotToastMode.TIE && onAddDetails != null) {
                        Text(
                            text = "补充细节",
                            style = typography.label.copy(fontWeight = FontWeight.Medium),
                            color = activeState.accentColor ?: colors.sealRed,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onAddDetails)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }

                    Text(
                        text = "撤销",
                        style = typography.label,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onUndo)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }

            // 3000ms linear-shrinking hemp-thread countdown bar
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
            ) {
                val trackY = size.height / 2f
                drawLine(
                    color = colors.ropeBase.copy(alpha = 0.22f),
                    start = Offset(0f, trackY),
                    end = Offset(size.width, trackY),
                    strokeWidth = size.height,
                )
                val remainingWidth = size.width * progress.value.coerceIn(0f, 1f)
                if (remainingWidth > 0.5f) {
                    drawLine(
                        color = threadColor.copy(alpha = 0.85f),
                        start = Offset(0f, trackY),
                        end = Offset(remainingWidth, trackY),
                        strokeWidth = size.height,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}
