package com.example.parcelfinder

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import com.example.parcelfinder.ui.ParcelFinderApp
import com.example.parcelfinder.ui.ParcelFinderViewModel
import com.example.parcelfinder.ui.share.SharedImageIntentDecision
import com.example.parcelfinder.ui.share.SharedImageIntentDeliveryGate
import com.example.parcelfinder.ui.share.SharedImageIntentPolicy
import com.example.parcelfinder.ui.theme.ParcelFinderTheme

class MainActivity : ComponentActivity() {
    private val parcelFinderViewModel by viewModels<ParcelFinderViewModel>()
    private val shareDeliveryGate = SharedImageIntentDeliveryGate()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleSharedImageIntent(intent)
        setContent {
            ParcelFinderTheme {
                ParcelFinderApp(parcelFinderViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE)
            handleSharedImageIntent(intent)
        else setIntent(intent)
    }

    private fun handleSharedImageIntent(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_SEND && incoming?.action != Intent.ACTION_SEND_MULTIPLE) return
        try {
            val markedConsumed = try {
                incoming.getBooleanExtra(EXTRA_SHARE_CONSUMED, false)
            } catch (_: RuntimeException) {
                false
            }
            if (!shareDeliveryGate.consume(
                    incoming,
                    markedConsumed = markedConsumed,
                )) return
            // This in-memory marker prevents a redelivered Intent from starting OCR twice.
            try { incoming.putExtra(EXTRA_SHARE_CONSUMED, true) } catch (_: RuntimeException) {
                // The identity gate still guards this Activity instance.
            }
            val streamUris = try {
                if (incoming.action == Intent.ACTION_SEND_MULTIPLE)
                    IntentCompat.getParcelableArrayListExtra(incoming, Intent.EXTRA_STREAM, Uri::class.java)
                        ?.map(Uri::toString).orEmpty()
                else listOfNotNull(IntentCompat.getParcelableExtra(
                    incoming, Intent.EXTRA_STREAM, Uri::class.java)?.toString())
            } catch (_: RuntimeException) {
                emptyList() // Malformed parcel data reaches the recoverable error page.
            }
            val clipUris = try {
                incoming.clipData?.let { clip ->
                    (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri?.toString() }
                }.orEmpty()
            } catch (_: RuntimeException) { emptyList() }
            val selection = SharedImageIntentPolicy.select(
                action = incoming.action,
                mimeType = incoming.type,
                streamUris = streamUris,
                clipUris = clipUris,
            )
            parcelFinderViewModel.startSharedImageBatch(
                selection.uriStrings,
                tooMany = selection.decision == SharedImageIntentDecision.TOO_MANY,
            )
        } finally {
            // Do not retain the caller's content Uri as this Activity's launch Intent.
            setIntent(Intent(this, MainActivity::class.java).apply { action = Intent.ACTION_MAIN })
        }
    }

    private companion object {
        const val EXTRA_SHARE_CONSUMED = "com.example.parcelfinder.extra.SHARE_CONSUMED"
    }
}
