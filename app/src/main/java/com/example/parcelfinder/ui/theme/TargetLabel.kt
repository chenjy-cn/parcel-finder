package com.example.parcelfinder.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

/** Retains the exact code (including leading zeros); wraps instead of ellipsizing it. */
internal fun targetLabelText(code: String, shelf: String?, codeColor: Color, shelfColor: Color): AnnotatedString =
    buildAnnotatedString {
        shelf?.takeIf(String::isNotBlank)?.let {
            withStyle(ParcelStyle.Shelf.toSpanStyle().copy(color = shelfColor)) { append(it); append(" · ") }
        }
        withStyle(ParcelStyle.TargetCode.toSpanStyle().copy(color = codeColor)) { append(code) }
    }

@Composable
internal fun TargetLabel(
    code: String,
    shelf: String?,
    modifier: Modifier = Modifier,
    codeColor: Color = MaterialTheme.colorScheme.onSurface,
    shelfColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(targetLabelText(code, shelf, codeColor, shelfColor), modifier = modifier,
        style = ParcelStyle.TargetCode, softWrap = true)
}

@Composable
internal fun WarningText(text: String, modifier: Modifier = Modifier,
    onDark: Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
    val color = if (onDark) ParcelStyle.WarningOnDark else ParcelStyle.WarningOnLight
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceXs)) {
        Text("⚠", style = ParcelStyle.Shelf, color = color)
        Text(text, style = ParcelStyle.Shelf, color = color, modifier = Modifier.weight(1f, fill = false))
    }
}
