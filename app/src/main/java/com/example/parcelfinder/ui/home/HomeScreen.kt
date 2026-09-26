package com.example.parcelfinder.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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

@Composable
fun HomeScreen(
    pickupCode: String,
    onPickupCodeChange: (String) -> Unit,
    onStartSearching: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showValidation by remember { mutableStateOf(false) }
    val validation = PickupCodeRules.validate(pickupCode)
    val focusManager = LocalFocusManager.current

    fun startSearching() {
        showValidation = true
        if (validation.isValid) {
            focusManager.clearFocus()
            onStartSearching()
        }
    }

    Scaffold(modifier = modifier) { contentPadding ->
        HomeContent(
            pickupCode = pickupCode,
            onPickupCodeChange = {
                onPickupCodeChange(it)
                if (showValidation) showValidation = false
            },
            error = validation.error.takeIf { showValidation },
            onStartSearching = ::startSearching,
            contentPadding = contentPadding,
        )
    }
}

@Composable
private fun HomeContent(
    pickupCode: String,
    onPickupCodeChange: (String) -> Unit,
    error: PickupCodeError?,
    onStartSearching: () -> Unit,
    contentPadding: PaddingValues,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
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
            Button(
                onClick = onStartSearching,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.start_searching))
            }
        }
    }
}
