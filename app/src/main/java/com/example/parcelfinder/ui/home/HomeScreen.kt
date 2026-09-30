package com.example.parcelfinder.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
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
    var listMessage by remember { mutableStateOf<String?>(null) }
    val validation = PickupCodeRules.validate(pickupCode)
    val focusManager = LocalFocusManager.current

    fun startSearch(action: () -> Boolean) {
        showValidation = true
        if (action()) {
            focusManager.clearFocus()
            listMessage = null
        } else if (targets.isEmpty() && pickupCode.isBlank()) {
            listMessage = "请先添加取件码"
        }
    }

    fun addTarget() {
        showValidation = true
        listMessage = when (onAddTarget()) {
            TargetAddResult.ADDED -> null
            TargetAddResult.ENRICHED -> "已补充货架信息"
            TargetAddResult.SHELF_CONFLICT -> "货架信息冲突，请核对原短信"
            TargetAddResult.EMPTY -> "请输入取件码"
            TargetAddResult.INVALID -> "只支持数字和普通连字符"
            TargetAddResult.DUPLICATE -> "该取件码已添加"
            TargetAddResult.LIMIT_REACHED -> "最多添加 ${SearchTargetList.MAX_TARGETS} 个目标"
        }
    }

    Scaffold(modifier = modifier) { contentPadding ->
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
            onStartSearching = { startSearch(onStartSearching) },
            onStartPhotoSearching = {
                if (onStartPhotoSearching()) focusManager.clearFocus()
            },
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
    listMessage: String?,
    onAddTarget: () -> Unit,
    onRemoveTarget: (String) -> Unit,
    onStartSearching: () -> Unit,
    onStartPhotoSearching: () -> Unit,
    contentPadding: PaddingValues,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.home_description),
                style = MaterialTheme.typography.bodyLarge,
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
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    // 不使用 Ascii（会提示 IME 强制 ASCII）；保留用户自行选择的语言/布局。
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Done,
                ),
            )
            Button(onClick = onAddTarget, modifier = Modifier.fillMaxWidth().testTag("add_target")) {
                Text("添加目标")
            }
            if (targets.isNotEmpty()) {
                Text("目标列表 (${targets.size}/${SearchTargetList.MAX_TARGETS})")
                targets.forEach { target ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(target.displayLabel, modifier = Modifier.weight(1f).testTag("target_${target.id}"))
                        TextButton(onClick = { onRemoveTarget(target.id) }) { Text("删除") }
                    }
                }
            }
            if (listMessage != null) {
                Text(listMessage, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = onStartSearching,
                modifier = Modifier.fillMaxWidth().testTag("camera_search_button"),
            ) {
                Text(stringResource(R.string.start_searching))
            }
            Button(
                onClick = onStartPhotoSearching,
                modifier = Modifier.fillMaxWidth().testTag("photo_search_button"),
            ) {
                Text(stringResource(R.string.photo_search))
            }
        }
    }
}
