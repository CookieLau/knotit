package com.knotit.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotPaletteEntry
import com.knotit.app.core.theme.KnotTheme

/**
 * Clean 12-swatch Oriental Mineral & Botanical color selector (2 rows × 6 columns).
 */
@Composable
fun EventColorPicker(
    selectedColorKey: String,
    onSelectColorKey: (String) -> Unit,
    modifier: Modifier = Modifier,
    showNames: Boolean = true,
) {
    val colors = KnotTheme.colors
    val rows = KnotPalette.entries.chunked(6)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rows.forEach { rowEntries ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                rowEntries.forEach { entry ->
                    ColorSwatchItem(
                        entry = entry,
                        isSelected = entry.key == selectedColorKey,
                        isDark = colors.isDark,
                        showName = showNames,
                        onClick = { onSelectColorKey(entry.key) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchItem(
    entry: KnotPaletteEntry,
    isSelected: Boolean,
    isDark: Boolean,
    showName: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val swatchColor = entry.color(isDark)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .semantics {
                contentDescription = entry.name
                selected = isSelected
            }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .then(
                    if (isSelected) {
                        Modifier.border(width = 1.8.dp, color = swatchColor, shape = CircleShape)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(if (isSelected) 24.dp else 26.dp)
                    .clip(CircleShape)
                    .background(swatchColor),
            )
        }

        if (showName) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = entry.name,
                style = typography.caption,
                color = if (isSelected) colors.textPrimary else colors.textMuted,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
