package com.knotit.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotTheme

/**
 * Soft Xuan-paper / raw-linen surface card with zero hard borders (DESIGN_SYSTEM.md §1.2 & §2.1).
 * Uses [KnotTheme.colors.surfaceCard] with a whisper-thin 4% ink hairline and generous padding.
 */
@Composable
fun SoftPaperCard(
    modifier: Modifier = Modifier,
    containerColor: Color = KnotTheme.colors.surfaceCard,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = KnotTheme.colors
    val shape = RoundedCornerShape(cornerRadius)

    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .border(width = 0.5.dp, color = colors.cardHairline, shape = shape)
            .then(clickModifier)
            .padding(contentPadding),
        content = content,
    )
}
