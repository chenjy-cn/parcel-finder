package com.example.parcelfinder.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.parcelfinder.R
import com.example.parcelfinder.domain.pickup.PickupCodeError
import com.example.parcelfinder.domain.pickup.PickupCodeRules
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.domain.pickup.SearchTargetList
import com.example.parcelfinder.domain.pickup.TargetAddResult
import com.example.parcelfinder.ui.theme.ParcelStyle
import com.example.parcelfinder.ui.theme.TargetLabel
import com.example.parcelfinder.ui.theme.WarningText

@Composable
fun HomeScreen(
    pickupCode: String,
    targets: List<SearchTarget>,
    onPickupCodeChange: (String) -> Unit,
    onAddTarget: () -> TargetAddResult,
    onRemoveTarget: (String) -> Unit,
    onStartSearching: () -> Boolean,
    onStartPhotoSearching: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    var showValidation by remember { mutableStateOf(false) }
    var listMessage by remember { mutableStateOf<TargetAddResult?>(null) }
    val validation = PickupCodeRules.validate(pickupCode)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun leaveInput() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    fun startSearch(action: () -> Boolean) {
        showValidation = true
        if (action()) {
            leaveInput()
            listMessage = null
        } else if (targets.isEmpty() && pickupCode.isBlank()) {
            listMessage = TargetAddResult.EMPTY
        }
    }

    fun addTarget() {
        showValidation = true
        listMessage = onAddTarget().takeUnless { it == TargetAddResult.ADDED }
    }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            HomeActionArea(
                onStartSearching = { startSearch(onStartSearching) },
                onStartPhotoSearching = {
                    leaveInput()
                    onStartPhotoSearching()
                },
            )
        },
    ) { contentPadding ->
        HomeContent(
            pickupCode = pickupCode,
            targets = targets,
            onPickupCodeChange = {
                onPickupCodeChange(it)
                if (showValidation) showValidation = false
                listMessage = null
            },
            error = validation.error.takeIf { showValidation && pickupCode.isNotBlank() },
            listMessage = listMessage,
            onAddTarget = ::addTarget,
            onRemoveTarget = onRemoveTarget,
            contentPadding = contentPadding,
        )
    }
}

@Composable
private fun HomeContent(
    pickupCode: String,
    targets: List<SearchTarget>,
    onPickupCodeChange: (String) -> Unit,
    error: PickupCodeError?,
    listMessage: TargetAddResult?,
    onAddTarget: () -> Unit,
    onRemoveTarget: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ParcelStyle.PageMargin, vertical = ParcelStyle.SpaceLg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = ParcelStyle.PageTitle,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.home_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = pickupCode,
                onValueChange = onPickupCodeChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pickup_code_input"),
                label = { Text(stringResource(R.string.pickup_code_label)) },
                placeholder = { Text(stringResource(R.string.pickup_code_placeholder)) },
                supportingText = error?.let {
                    {
                        Text(
                            stringResource(
                                when (it) {
                                    PickupCodeError.EMPTY -> R.string.pickup_code_empty_error
                                    PickupCodeError.UNSUPPORTED_CHARACTERS -> R.string.pickup_code_characters_error
                                },
                            ),
                        )
                    }
                },
                isError = error != null,
                shape = ParcelStyle.ControlShape,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    // 不使用 Ascii（会提示 IME 强制 ASCII）；保留用户自行选择的语言/布局。
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Done,
                ),
            )
            OutlinedButton(onClick = onAddTarget, shape = ParcelStyle.ControlShape,
                modifier = Modifier.fillMaxWidth().heightIn(min = ParcelStyle.TouchSize).testTag("add_target")) {
                Text(stringResource(R.string.home_add))
            }
            if (targets.isEmpty()) {
                Text(
                    stringResource(R.string.home_empty_targets),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("home_empty_targets"),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.home_targets_count, targets.size, SearchTargetList.MAX_TARGETS),
                        style = MaterialTheme.typography.titleMedium)
                    targets.forEach { target ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                TargetLabel(target.code, target.shelfHint, modifier = Modifier.testTag("target_${target.id}"))
                                if (target.hasShelfConflict) WarningText(
                                    stringResource(R.string.home_shelf_conflict_explanation),
                                )
                            }
                            val deleteDescription = stringResource(R.string.home_delete_target_named, target.code)
                            TextButton(
                                onClick = { onRemoveTarget(target.id) },
                                modifier = Modifier.semantics { contentDescription = deleteDescription },
                            ) {
                                Text(stringResource(R.string.home_delete_target))
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
            if (listMessage != null) {
                val message = when (listMessage) {
                        TargetAddResult.EMPTY -> stringResource(R.string.home_add_first)
                        TargetAddResult.INVALID -> stringResource(R.string.pickup_code_characters_error)
                        TargetAddResult.DUPLICATE -> stringResource(R.string.home_duplicate)
                        TargetAddResult.LIMIT_REACHED -> stringResource(R.string.home_target_limit, SearchTargetList.MAX_TARGETS)
                        TargetAddResult.ENRICHED -> stringResource(R.string.home_shelf_enriched)
                        TargetAddResult.SHELF_CONFLICT -> stringResource(R.string.home_shelf_conflict)
                        else -> ""
                    }
                if (listMessage == TargetAddResult.ENRICHED) Text(message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface)
                else WarningText(message)
            }
        }
    }
}

@Composable
private fun HomeActionArea(
    onStartSearching: () -> Unit,
    onStartPhotoSearching: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = ParcelStyle.PageMargin, vertical = ParcelStyle.SpaceSm),
        verticalArrangement = Arrangement.spacedBy(ParcelStyle.SpaceSm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Button(
            onClick = onStartSearching,
            shape = ParcelStyle.ControlShape,
            modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).heightIn(min = ParcelStyle.ActionHeight)
                .testTag("camera_search_button"),
        ) { Text(stringResource(R.string.start_searching)) }
        OutlinedButton(
            onClick = onStartPhotoSearching,
            shape = ParcelStyle.ControlShape,
            modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).heightIn(min = ParcelStyle.TouchSize)
                .testTag("photo_search_button"),
        ) { Text(stringResource(R.string.photo_search)) }
    }
}
