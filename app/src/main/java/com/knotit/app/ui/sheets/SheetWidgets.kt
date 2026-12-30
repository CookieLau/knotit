package com.knotit.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotTheme

/** Soft borderless tonal chip (selected = accent tint, unselected = faint ink tint). */
@Composable
fun SoftChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = KnotTheme.colors.textPrimary,
) {
    val colors = KnotTheme.colors
    val bg = if (selected) accent.copy(alpha = 0.18f) else colors.textPrimary.copy(alpha = 0.05f)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 34.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = KnotTheme.typography.bodySmall,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ColorBead(color: Color, modifier: Modifier = Modifier, size: Dp = 12.dp) {
    Box(modifier = modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun SheetLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = KnotTheme.typography.caption,
        color = KnotTheme.colors.textMuted,
        modifier = modifier,
    )
}

/** Borderless text field on a faint tonal surface. */
@Composable
fun SoftTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    tonal: Boolean = true,
) {
    val colors = KnotTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        minLines = minLines,
        textStyle = KnotTheme.typography.body.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.textPrimary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .then(if (tonal) Modifier.background(colors.textPrimary.copy(alpha = 0.04f)) else Modifier)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (value.isEmpty()) {
                    Text(placeholder, style = KnotTheme.typography.body, color = colors.textMuted)
                }
                inner()
            }
        },
    )
}

/** Explicit primary action button for write/edit sheets. */
@Composable
fun SheetPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = KnotTheme.colors.sealRed,
) {
    val colors = KnotTheme.colors
    val contentColor = if (colors.isDark) colors.bgPrimary else colors.surfaceSheet
    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .clip(RoundedCornerShape(16.dp))
            .background(accent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = KnotTheme.typography.body.copy(fontWeight = FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Standard unsaved-changes discard confirmation dialog for write/edit sheets. */
@Composable
fun SheetDiscardDialog(
    onContinueEditing: () -> Unit,
    onDiscard: () -> Unit,
) {
    val colors = KnotTheme.colors
    AlertDialog(
        onDismissRequest = onContinueEditing,
        title = { Text("放弃未保存的更改？") },
        text = { Text("当前修改尚未保存，离开后将不会生效。") },
        confirmButton = {
            TextButton(onClick = onDiscard) {
                Text("放弃", color = colors.sealRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onContinueEditing) {
                Text("继续编辑")
            }
        },
    )
}
