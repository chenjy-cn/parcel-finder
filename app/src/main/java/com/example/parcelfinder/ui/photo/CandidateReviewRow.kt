package com.example.parcelfinder.ui.photo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.parcelfinder.R
import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.ui.theme.ParcelStyle
import com.example.parcelfinder.ui.theme.TargetLabel
import com.example.parcelfinder.ui.theme.WarningText
import androidx.compose.ui.unit.dp

/** Stateless rendering; HIGH/POSSIBLE selection remains owned by the existing Review state. */
@Composable
internal fun CandidateReviewRow(
    candidate: PickupCodeCandidate,
    selected: Boolean,
    enabled: Boolean,
    shelfConflict: Boolean,
    debugSource: String?,
    onCheckedChange: (Boolean) -> Unit,
) {
    val selectDescription = if (candidate.shelfHint.isBlank()) {
        stringResource(R.string.photo_select_candidate, candidate.targetCode)
    } else stringResource(R.string.photo_select_candidate_shelf, candidate.targetCode, candidate.shelfHint)
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("candidate_${candidate.targetCode}"),
        shape = ParcelStyle.ControlShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(end = ParcelStyle.SpaceMd, top = ParcelStyle.SpaceXs, bottom = ParcelStyle.SpaceXs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = selected, enabled = enabled, onCheckedChange = onCheckedChange,
                modifier = Modifier.semantics { contentDescription = selectDescription },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceXs)) {
                TargetLabel(candidate.targetCode, candidate.shelfHint)
                if (candidate.fullCode != candidate.targetCode) Text(stringResource(R.string.photo_full_code, candidate.fullCode),
                    style = ParcelStyle.Shelf, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (candidate.confidence == ExtractionConfidence.POSSIBLE) {
                    WarningText(stringResource(R.string.photo_possible_code))
                }
                if (shelfConflict) WarningText(stringResource(R.string.photo_shelf_conflict))
                debugSource?.let { Text("OCR: $it", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
