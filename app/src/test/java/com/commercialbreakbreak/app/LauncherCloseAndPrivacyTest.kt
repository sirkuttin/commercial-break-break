package com.commercialbreakbreak.app

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When Stop is offered (the launcher's Close, contract 3) and who may read Continue watching. */
class LauncherCloseAndPrivacyTest {

    private val stop = PlaybackState.ACTION_STOP

    @Test
    fun pageOffersStopOnlyInTheSmallWindow() {
        val hold = NowPlaying.Hold()
        assertEquals(0L, hold.stopAction)
        hold.smallWindow(1_000)
        assertEquals(stop, hold.stopAction)
        hold.shown(2_000)
        assertEquals(0L, hold.stopAction)
        hold.smallWindow(3_000)
        hold.outOfSmallWindow()
        assertEquals(0L, hold.stopAction)
        hold.smallWindow(4_000)
        hold.gone(5_000)
        assertEquals(0L, hold.stopAction)
        // The screen off and on again with the window still up.
        hold.smallWindow(6_000)
        assertEquals(stop, hold.stopAction)
    }

    @Test
    fun playerStopDoesNothingOutOfTheSmallWindow() {
        var closed = 0
        val windowStop = NativePlayerSession.WindowStop { closed++ }
        windowStop.stop()
        assertEquals(0, closed)
        windowStop.small = true
        windowStop.stop()
        assertEquals(1, closed)
        windowStop.small = false
        windowStop.stop()
        assertEquals(1, closed)
    }

    @Test
    fun onlyATvsSessionGuardsStop() {
        assertEquals("guarded", sessionPlayer(true, "plain") { "guarded" })
        assertEquals("plain", sessionPlayer(false, "plain") { error("phones get the plain player") })
    }

    private val own = 10_001
    private val other = 10_002
    private val launcher = ContinueWatching.LAUNCHER_PACKAGE
    private val release = ContinueWatching.LAUNCHER_CERT
    private val ownCert = "aa".repeat(32)

    private fun mayRead(
        uid: Int = other,
        packages: List<String> = listOf(launcher),
        certs: Set<String> = setOf(release),
        shared: Boolean = true,
        debuggable: Boolean = false,
    ) = ContinueWatching.mayRead(shared, uid, own, debuggable, packages, { certs }, { setOf(ownCert) })

    @Test
    fun releaseBuildReaders() {
        assertTrue(mayRead())
        assertTrue(mayRead(uid = own, packages = emptyList()))
        // A rotated key: the release certificate is in the history.
        assertTrue(mayRead(certs = setOf("bb".repeat(32), release)))
        assertFalse(mayRead(packages = listOf("com.example.spy")))
        assertFalse(mayRead(packages = emptyList()))
        assertFalse(mayRead(certs = setOf("bb".repeat(32))))
        assertFalse(mayRead(certs = emptySet()))
        assertFalse(mayRead(certs = setOf(ownCert)))
        assertFalse(mayRead(uid = ContinueWatching.SHELL_UID, packages = listOf("com.android.shell")))
    }

    @Test
    fun debuggableBuildAlsoLetsInAdbAndItsOwnKey() {
        assertTrue(mayRead(debuggable = true, certs = setOf(ownCert)))
        assertTrue(mayRead(debuggable = true, uid = ContinueWatching.SHELL_UID, packages = listOf("com.android.shell")))
        assertFalse(mayRead(debuggable = true, packages = listOf("com.example.spy"), certs = setOf(ownCert)))
        assertFalse(mayRead(debuggable = true, certs = setOf("bb".repeat(32))))
    }

    @Test
    fun sharingOffGivesNobodyAnything() {
        assertFalse(mayRead(shared = false))
        assertFalse(mayRead(shared = false, uid = own))
        assertFalse(mayRead(shared = false, debuggable = true, uid = ContinueWatching.SHELL_UID))
    }
}
