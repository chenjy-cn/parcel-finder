package com.example.parcelfinder.ui.camera

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.parcelfinder.ui.theme.CameraOverlayTheme
import com.example.parcelfinder.ui.theme.ParcelStyle

/** Presentation only: hiding the dock never starts, stops, or resets a benchmark. */
@Composable
internal fun CameraDebugDock(
    enabled: Boolean,
    benchmarkActive: Boolean,
    modifier: Modifier = Modifier,
    panels: CameraPanelState = remember { CameraPanelState() },
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!enabled || panels.current == CameraPanelState.Panel.TARGETS) return
    val expanded = panels.current == CameraPanelState.Panel.DEBUG
    BackHandler(enabled = expanded, onBack = panels::closeDebug)
    CameraOverlayTheme {
        Column(modifier = modifier, horizontalAlignment = Alignment.End) {
            Surface(
                shape = ParcelStyle.PanelShape,
                color = ParcelStyle.PanelSurface,
                contentColor = ParcelStyle.OnOverlay,
                border = BorderStroke(0.5.dp, ParcelStyle.OverlayOutline),
                modifier = if (expanded) Modifier.fillMaxWidth()
                    .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.55f)
                    .testTag("camera_debug_panel") else Modifier,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (expanded) Text(
                            "开发工具", color = ParcelStyle.OverlaySecondary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f).padding(start = ParcelStyle.SpaceLg),
                        )
                        TextButton(
                            onClick = panels::toggleDebug,
                            contentPadding = PaddingValues(horizontal = ParcelStyle.SpaceLg),
                            modifier = Modifier.heightIn(min = ParcelStyle.TouchSize).testTag("camera_debug_toggle"),
                        ) {
                            Text(
                                if (expanded) "收起" else if (benchmarkActive) "调试 · 记录中" else "调试",
                                style = MaterialTheme.typography.labelMedium,
                                color = ParcelStyle.OnOverlay,
                            )
                        }
                    }
                    if (expanded) Column(
                        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        content = content,
                    )
                }
            }
        }
    }
}
