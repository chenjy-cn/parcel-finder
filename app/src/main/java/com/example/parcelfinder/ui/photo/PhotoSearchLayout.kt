package com.example.parcelfinder.ui.photo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.parcelfinder.R
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.ui.theme.ParcelStyle

/** Footer is a measured sibling of the scrolling body, not an overlay. Insets are applied once. */
@Composable
internal fun PhotoSearchLayout(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxSize().safeDrawingPadding()
            .padding(horizontal = ParcelStyle.PageMargin, vertical = ParcelStyle.SpaceSm),
        verticalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceMd),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.testTag("photo_back")) {
                Text(stringResource(R.string.back))
            }
            Text(stringResource(R.string.photo_title), style = ParcelStyle.PageTitle, modifier = Modifier.weight(1f))
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .testTag("photo_scroll_content"),
            verticalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceMd),
            content = content,
        )
        Surface(modifier = Modifier.fillMaxWidth().testTag("photo_action_area")) {
            Column(verticalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceSm)) {
                HorizontalDivider()
                actions()
            }
        }
    }
}

@Composable
internal fun PhotoSearchActions(
    hasCandidates: Boolean,
    imported: Boolean,
    canAdd: Boolean,
    onAdd: () -> Unit,
    onStartCamera: () -> Unit,
    onChooseAnother: () -> Unit,
) {
    if (hasCandidates) {
        Button(
            onClick = if (imported) onStartCamera else onAdd,
            enabled = imported || canAdd,
            shape = ParcelStyle.ControlShape,
            modifier = Modifier.fillMaxWidth().heightIn(min = ParcelStyle.ActionHeight)
                .testTag(if (imported) "start_camera_after_import" else "add_imported_targets"),
        ) {
            Text(stringResource(if (imported) R.string.photo_start_camera else R.string.photo_add_targets))
        }
    }
    OutlinedButton(
        onClick = onChooseAnother,
        shape = ParcelStyle.ControlShape,
        modifier = Modifier.fillMaxWidth().heightIn(min = ParcelStyle.TouchSize).testTag("photo_change_photo"),
    ) { Text(stringResource(R.string.photo_choose_another)) }
}

/** Filter all import evidence, independent of scroll position; preserve duplicate Shelf evidence. */
internal fun selectedImportCandidates(candidates: List<PickupCodeCandidate>, selected: Set<String>): List<PickupCodeCandidate> =
    candidates.filter { it.targetCode in selected }
