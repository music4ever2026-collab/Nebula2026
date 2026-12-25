package de.firetvstick2k2.nebulastream.vault

import org.junit.Assert.*
import org.junit.Test

class PrivateVideoPreviewPolicyTest {
    @Test fun landscapeAndPortraitFitBoundedEdge() {
        assertEquals(360 to 202, PrivateVideoPreviewPolicy.scaledSize(1920, 1080))
        assertEquals(202 to 360, PrivateVideoPreviewPolicy.scaledSize(1080, 1920))
    }

    @Test fun smallVideoNotEnlargedAndExtremeAspectStaysPositive() {
        assertEquals(160 to 90, PrivateVideoPreviewPolicy.scaledSize(160, 90))
        assertEquals(360 to 1, PrivateVideoPreviewPolicy.scaledSize(4096, 1))
    }

    @Test fun invalidOrOversizedSourceDoesNotDecode() {
        assertNull(PrivateVideoPreviewPolicy.scaledSize(0, 1080))
        assertNull(PrivateVideoPreviewPolicy.scaledSize(1920, -1))
        assertNull(PrivateVideoPreviewPolicy.scaledSize(20000, 1080))
        assertNull(PrivateVideoPreviewPolicy.scaledSize(8192, 8192))
    }
}
