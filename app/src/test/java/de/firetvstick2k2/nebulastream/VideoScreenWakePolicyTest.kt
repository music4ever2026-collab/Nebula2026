package de.firetvstick2k2.nebulastream

import org.junit.Assert.*
import org.junit.Test

class VideoScreenWakePolicyTest {
    @Test fun activeVideoAndIntendedBufferingKeepScreenOn() {
        assertTrue(VideoScreenWakePolicy.playback(true, true, false, false, false))
        assertTrue(VideoScreenWakePolicy.playback(false, true, true, false, false))
    }
    @Test fun pausedIdleAndEndedReleaseScreen() {
        assertFalse(VideoScreenWakePolicy.playback(false, false, false, false, false))
        assertFalse(VideoScreenWakePolicy.playback(false, false, true, false, false))
        assertFalse(VideoScreenWakePolicy.playback(false, true, false, false, false))
    }
    @Test fun failuresAndSuppressedPlaybackReleaseScreen() {
        assertFalse(VideoScreenWakePolicy.playback(true, true, false, true, false))
        assertFalse(VideoScreenWakePolicy.playback(false, true, true, false, true))
    }
    @Test fun onlyVisiblePrivateVideoDialogMayHoldDisplay() {
        assertTrue(VideoScreenWakePolicy.visibleVideo(true, true, true))
        assertFalse(VideoScreenWakePolicy.visibleVideo(false, true, true))
        assertFalse(VideoScreenWakePolicy.visibleVideo(true, false, true))
        assertFalse(VideoScreenWakePolicy.visibleVideo(true, true, false))
    }
    @Test fun separateVideoDialogOnlyHoldsDisplayDuringVisiblePlayback() {
        fun wake(open: Boolean, foreground: Boolean, playing: Boolean, buffering: Boolean = false,
                 intended: Boolean = playing, failed: Boolean = false, suppressed: Boolean = false): Boolean =
            VideoScreenWakePolicy.visibleVideo(open, foreground,
                VideoScreenWakePolicy.playback(playing, intended, buffering, failed, suppressed))
        assertFalse(wake(false, true, true)) // results/closed player
        assertTrue(wake(true, true, false, buffering = true, intended = true))
        assertTrue(wake(true, true, true))
        assertFalse(wake(true, true, false)) // pause/end
        assertFalse(wake(true, false, true)) // background
        assertFalse(wake(true, true, true, failed = true))
        assertFalse(wake(true, true, true, suppressed = true))
    }
    @Test fun normalBrowserReadingOrPausedVideoDoesNotHoldDisplay() {
        assertFalse(VideoScreenWakePolicy.browser(VideoScreenWakePolicy.BROWSER_UNKNOWN, false, true))
        assertFalse(VideoScreenWakePolicy.browser(VideoScreenWakePolicy.BROWSER_INACTIVE, false, true))
        assertTrue(VideoScreenWakePolicy.browser(VideoScreenWakePolicy.BROWSER_PLAYING, false, true))
        assertFalse(VideoScreenWakePolicy.browser(VideoScreenWakePolicy.BROWSER_PLAYING, false, false))
    }
    @Test fun fullscreenFallbackEndsWhenClosedOrKnownPaused() {
        assertTrue(VideoScreenWakePolicy.browser(VideoScreenWakePolicy.BROWSER_UNKNOWN, true, true))
        assertFalse(VideoScreenWakePolicy.browser(VideoScreenWakePolicy.BROWSER_INACTIVE, true, true))
        assertFalse(VideoScreenWakePolicy.browser(VideoScreenWakePolicy.BROWSER_UNKNOWN, true, false))
        assertFalse(VideoScreenWakePolicy.browser(99, true, true))
    }
}
