package com.example.parcelfinder.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat

/** Changes appearance only, not edge-to-edge policy, window sizing or the Preview viewport. */
@Composable
@Suppress("DEPRECATION") // Pre-35 system bars still need an explicit background as well as icon contrast.
internal fun ParcelSystemBars(camera: Boolean) {
    val activity = LocalContext.current.activityOrNull() ?: return
    val background = if (camera) ParcelStyle.OverlayBase else MaterialTheme.colorScheme.background
    SideEffect {
        activity.window.statusBarColor = background.toArgb()
        activity.window.navigationBarColor = background.toArgb()
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        val darkIcons = background.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = darkIcons
        controller.isAppearanceLightNavigationBars = darkIcons
    }
}

private tailrec fun Context.activityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activityOrNull()
    else -> null
}
