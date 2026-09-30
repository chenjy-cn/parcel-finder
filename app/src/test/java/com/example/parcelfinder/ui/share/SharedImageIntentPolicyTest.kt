package com.example.parcelfinder.ui.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedImageIntentPolicyTest {
    private val one = listOf("content://example/one")

    @Test fun singleShareAccepted() {
        assertEquals(one, SharedImageIntentPolicy.select(
            SharedImageIntentPolicy.ACTION_SEND, "image/png", one, emptyList()).uriStrings)
    }

    @Test fun multipleShareAcceptsTwoAndFiveInOrder() {
        val five = (1..5).map { "content://example/$it" }
        assertEquals(five, SharedImageIntentPolicy.select(
            SharedImageIntentPolicy.ACTION_SEND_MULTIPLE, "image/jpeg", five, emptyList()).uriStrings)
    }

    @Test fun clipDataFallbackAndDuplicateMirrors() {
        val two = listOf("content://example/one", "content://example/two")
        assertEquals(two, SharedImageIntentPolicy.select(
            SharedImageIntentPolicy.ACTION_SEND_MULTIPLE, "image/*", emptyList(), two + two).uriStrings)
        assertEquals(two, SharedImageIntentPolicy.select(
            SharedImageIntentPolicy.ACTION_SEND_MULTIPLE, "image/*", one, two).uriStrings)
    }

    @Test fun moreThanTenRejectedWithoutTruncation() {
        assertEquals(10, SharedImageIntentPolicy.select(
            SharedImageIntentPolicy.ACTION_SEND_MULTIPLE, "image/png",
            (1..10).map { "content://example/$it" }, emptyList()).uriStrings.size)
        assertEquals(SharedImageIntentDecision.TOO_MANY, SharedImageIntentPolicy.select(
            SharedImageIntentPolicy.ACTION_SEND_MULTIPLE, "image/png",
            (1..11).map { "content://example/$it" }, emptyList()).decision)
    }

    @Test fun malformedAndNonImageRejected() {
        listOf("text/plain", "video/mp4", "application/pdf", "image/", null).forEach { mime ->
            assertEquals(SharedImageIntentDecision.REJECT,
                SharedImageIntentPolicy.select(SharedImageIntentPolicy.ACTION_SEND, mime, one, emptyList()).decision)
        }
        assertEquals(SharedImageIntentDecision.REJECT, SharedImageIntentPolicy.select(
            SharedImageIntentPolicy.ACTION_SEND, "image/png", listOf("file:///tmp/a"), emptyList()).decision)
        assertEquals(SharedImageIntentDecision.REJECT, SharedImageIntentPolicy.select(
            SharedImageIntentPolicy.ACTION_SEND_MULTIPLE, "image/png", emptyList(), emptyList()).decision)
    }

    @Test fun unknownActionIgnored() {
        assertEquals(SharedImageIntentDecision.IGNORE, SharedImageIntentPolicy.select(
            "android.intent.action.MAIN", "image/png", one, emptyList()).decision)
    }

    @Test fun deliveryGateRejectsSameIntentButAcceptsNewOne() {
        val gate = SharedImageIntentDeliveryGate()
        val intent = Any()
        assertTrue(gate.consume(intent, false))
        assertFalse(gate.consume(intent, false))
        assertFalse(SharedImageIntentDeliveryGate().consume(intent, true))
        assertTrue(gate.consume(Any(), false))
    }
}
