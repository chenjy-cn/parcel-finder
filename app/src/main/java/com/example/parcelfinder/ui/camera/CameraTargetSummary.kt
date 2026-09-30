package com.example.parcelfinder.ui.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.parcelfinder.R
import com.example.parcelfinder.domain.feedback.FoundFeedbackState
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.ui.targetDisplayText
import com.example.parcelfinder.ui.theme.CameraOverlayTheme
import com.example.parcelfinder.ui.theme.ParcelStyle
import com.example.parcelfinder.ui.theme.TargetLabel
import com.example.parcelfinder.ui.theme.WarningText

internal data class TargetSummaryLayout(
    val previewTargets: List<SearchTarget>,
    val allTargets: List<SearchTarget>,
    val canExpand: Boolean,
    val previewMaxLines: Int,
)

/** Sorts only the presentation; search identity, matching order, and per-target state are unchanged. */
internal fun targetSummaryLayout(
    targets: List<SearchTarget>,
    targetStates: Map<String, FoundFeedbackState>,
): TargetSummaryLayout {
    val ordered = targets.withIndex()
        .sortedWith(compareBy<IndexedValue<SearchTarget>> {
            targetStates[it.value.id] == FoundFeedbackState.FOUND
        }.thenBy { it.index })
        .map { it.value }
    return TargetSummaryLayout(
        previewTargets = if (targets.size > 10) ordered.take(6) else ordered,
        allTargets = ordered,
        canExpand = targets.size > 6,
        previewMaxLines = if (targets.size > 6) 2 else Int.MAX_VALUE,
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CameraTopOverlay(
    targets: List<SearchTarget>,
    targetStates: Map<String, FoundFeedbackState>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    panels: CameraPanelState = remember { CameraPanelState() },
) {
    val foundCount = targets.count { targetStates[it.id] == FoundFeedbackState.FOUND }
    val allFound = targets.isNotEmpty() && foundCount == targets.size
    val layout = targetSummaryLayout(targets, targetStates)
    val configuration = LocalConfiguration.current
    // Small screens / large type can use the sheet even with <= 6 targets.
    val canExpand = layout.canExpand || configuration.fontScale > 1.2f || configuration.screenWidthDp < 360
    CameraOverlayTheme {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = ParcelStyle.CameraHeaderShape,
            color = ParcelStyle.TopSurface,
            contentColor = ParcelStyle.OnOverlay,
        ) {
            Column(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(start = ParcelStyle.SpaceLg, end = ParcelStyle.SpaceLg, bottom = ParcelStyle.SpaceMd),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = onBack,
                        contentPadding = PaddingValues(horizontal = ParcelStyle.SpaceXs),
                        modifier = Modifier.heightIn(min = ParcelStyle.TouchSize).testTag("camera_back"),
                    ) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = null,
                            tint = ParcelStyle.OnOverlay, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(ParcelStyle.SpaceXs))
                        Text(stringResource(R.string.back), color = ParcelStyle.OnOverlay)
                    }
                    if (canExpand) {
                        val description = stringResource(R.string.camera_expand_targets, targets.size)
                        TextButton(
                            onClick = panels::openTargets,
                            modifier = Modifier.heightIn(min = ParcelStyle.TouchSize).testTag("camera_target_expand")
                                .semantics { contentDescription = description },
                        ) {
                            Text(stringResource(R.string.camera_view_all), color = ParcelStyle.OnOverlay)
                        }
                    }
                }
                Text(
                    if (allFound) stringResource(R.string.camera_all_found, foundCount, targets.size)
                    else stringResource(R.string.camera_searching_count, targets.size),
                    style = ParcelStyle.CameraTitle,
                    modifier = Modifier.testTag("target_match_status"),
                )
                if (!allFound) {
                    Text(
                        stringResource(R.string.camera_found_count, foundCount, targets.size),
                        style = ParcelStyle.Shelf,
                        color = ParcelStyle.OverlaySecondary,
                    )
                }
                Spacer(Modifier.height(ParcelStyle.SpaceSm))
                TargetFlow(
                    layout.previewTargets, targetStates, layout.previewMaxLines,
                    modifier = Modifier.heightIn(max = configuration.screenHeightDp.dp * 0.28f)
                        .verticalScroll(rememberScrollState()).testTag("camera_target_summary"),
                )
            }
        }
        if (panels.current == CameraPanelState.Panel.TARGETS) {
            ModalBottomSheet(
                onDismissRequest = panels::closeTargets,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                modifier = Modifier.fillMaxHeight(0.65f).testTag("camera_target_panel"),
                shape = ParcelStyle.SheetShape,
                containerColor = ParcelStyle.PanelSurface,
                contentColor = ParcelStyle.OnOverlay,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ParcelStyle.PageMargin),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.camera_target_list_title), style = ParcelStyle.CameraTitle)
                        Text(stringResource(R.string.camera_found_count, foundCount, targets.size),
                            style = ParcelStyle.Shelf, color = ParcelStyle.OverlaySecondary)
                    }
                    TextButton(onClick = panels::closeTargets,
                        modifier = Modifier.heightIn(min = ParcelStyle.TouchSize).testTag("camera_target_close")) {
                        Text(stringResource(R.string.camera_collapse_targets), color = ParcelStyle.OnOverlay)
                    }
                }
                Spacer(Modifier.height(ParcelStyle.SpaceSm))
                LazyColumn(
                    modifier = Modifier.weight(1f).testTag("camera_target_list"),
                    contentPadding = PaddingValues(start = ParcelStyle.PageMargin,
                        end = ParcelStyle.PageMargin, bottom = ParcelStyle.PageMargin),
                    verticalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceXs),
                ) {
                    items(layout.allTargets, key = SearchTarget::id) { target ->
                        TargetListRow(target, targetStates[target.id] == FoundFeedbackState.FOUND)
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun TargetFlow(
    targets: List<SearchTarget>,
    targetStates: Map<String, FoundFeedbackState>,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceXs),
        verticalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceXs),
        maxLines = maxLines,
    ) {
        targets.forEach { target ->
            val found = targetStates[target.id] == FoundFeedbackState.FOUND
            val spoken = stringResource(
                if (found) R.string.camera_target_found_description else R.string.camera_target_searching_description,
                targetDisplayText(target),
            )
            Surface(
                shape = ParcelStyle.TagShape,
                color = if (found) ParcelStyle.FoundSurface else ParcelStyle.SearchingSurface,
                border = BorderStroke(0.5.dp, if (found) ParcelStyle.FoundOnDark else ParcelStyle.OverlayOutline),
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }
                    .testTag("target_status_${target.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = ParcelStyle.SpaceSm, vertical = ParcelStyle.SpaceXs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceXs),
                ) {
                    Text(if (found) "✓" else "○", style = ParcelStyle.TargetCode,
                        color = if (found) ParcelStyle.FoundOnDark else ParcelStyle.OverlaySecondary)
                    Column(Modifier.weight(1f, fill = false)) {
                        TargetLabel(target.code, target.shelfHint, codeColor = ParcelStyle.OnOverlay,
                            shelfColor = ParcelStyle.OverlaySecondary)
                        if (target.hasShelfConflict) WarningText(
                            stringResource(R.string.target_shelf_conflict_short), onDark = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetListRow(target: SearchTarget, found: Boolean) {
    val spoken = stringResource(if (found) R.string.camera_target_found_description
        else R.string.camera_target_searching_description, targetDisplayText(target))
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = ParcelStyle.SpaceSm)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .testTag("target_list_${target.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceSm),
    ) {
        Text(if (found) "✓" else "○", style = ParcelStyle.TargetCode,
            color = if (found) ParcelStyle.FoundOnDark else ParcelStyle.OverlaySecondary)
        Column(Modifier.weight(1f)) {
            TargetLabel(target.code, target.shelfHint, codeColor = ParcelStyle.OnOverlay,
                shelfColor = ParcelStyle.OverlaySecondary)
            if (target.hasShelfConflict) WarningText(
                stringResource(R.string.home_shelf_conflict_explanation), onDark = true)
        }
        Text(stringResource(if (found) R.string.camera_target_found else R.string.camera_target_searching),
            style = ParcelStyle.Shelf, color = ParcelStyle.OverlaySecondary)
    }
}
