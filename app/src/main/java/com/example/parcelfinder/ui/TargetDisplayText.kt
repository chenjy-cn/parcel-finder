package com.example.parcelfinder.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.parcelfinder.R
import com.example.parcelfinder.domain.pickup.SearchTarget

/** Localized presentation only; Camera identity and SavedState still use target.code. */
@Composable
internal fun targetDisplayText(target: SearchTarget): String = buildString {
    target.shelfHint?.let { append(it).append(" · ") }
    append(target.code)
    if (target.hasShelfConflict) append(' ').append(stringResource(R.string.target_shelf_conflict))
}
