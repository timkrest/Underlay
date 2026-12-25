// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import com.timkrest.underlay.UnderlaySource
import com.timkrest.underlay.testing.BlurredImage
import com.timkrest.underlay.testing.FakeHostCapture
import com.timkrest.underlay.testing.FakeImage
import com.timkrest.underlay.testing.FakeSnapshotBlur
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HostSnapshotTest {

    private val host = FakeHostCapture()
    private val blur = FakeSnapshotBlur()
    private val reports = mutableListOf<UnderlaySource>()
    private var onReport: (UnderlaySource) -> Unit = {}

    @Test
    fun `only the tint shows before the first blur`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        assertEquals(UnderlaySource.Pending, snapshot.source)

        val captured = host.landNext()

        val image = assertIs<BlurredImage>(snapshot.image)
        assertSame(captured, image.capture)
        assertEquals(SIGMA, image.sigma)
        assertEquals(listOf(UnderlaySource.Snapshot), reports)
    }

    @Test
    fun `a failed first capture falls back until one succeeds`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.fail()

        snapshot.capture(SIGMA)
        assertEquals(UnderlaySource.Fallback, snapshot.source, "what is on screen stays until a capture lands")
        host.landNext()

        assertEquals(listOf(UnderlaySource.Fallback, UnderlaySource.Pending, UnderlaySource.Snapshot), reports)
    }

    @Test
    fun `a failed recapture keeps the snapshot on screen`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.landNext()
        val shown = snapshot.image

        snapshot.capture(SIGMA)
        host.fail()

        assertSame(shown, snapshot.image)
        assertEquals(UnderlaySource.Snapshot, snapshot.source)
    }

    @Test
    fun `captures asked during one run once after it`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        repeat(3) { snapshot.captureWhenIdle(SIGMA) }
        assertEquals(1, host.requests.size, "one capture in flight at a time")

        host.landNext()
        assertEquals(2, host.requests.size, "the waiting draws are captured together, once")

        host.landNext()
        assertEquals(2, host.requests.size)
    }

    @Test
    fun `a capture asked during a failing one still runs`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        snapshot.captureWhenIdle(SIGMA)

        host.fail()

        assertEquals(2, host.requests.size)
    }

    @Test
    fun `a host draw over a host just turned secure reports nothing until the next check`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.landNext()
        host.access = HostAccess.Forbidden

        snapshot.captureWhenIdle(SIGMA)
        assertEquals(UnderlaySource.Snapshot, reports.last(), "an overlay removed from this report would crash the host's draw")

        snapshot.recheckHost()
        assertEquals(UnderlaySource.Fallback, reports.last())
    }

    @Test
    fun `an explicit capture drops the one in flight`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        val stale = host.requests.single()

        snapshot.capture(SIGMA)
        stale.complete(CaptureResult.Captured(FakeImage("stale")))
        val fresh = host.landNext()

        assertSame(fresh, assertIs<BlurredImage>(snapshot.image).capture)
    }

    @Test
    fun `a new radius reblurs the last capture`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        val captured = host.landNext()

        snapshot.reblur(SIGMA)
        snapshot.reblur(OTHER_SIGMA)

        assertSame(captured, assertIs<BlurredImage>(snapshot.image).capture)
        assertEquals(listOf(SIGMA, OTHER_SIGMA), blur.sigmas, "the same radius was blurred twice")
        assertEquals(1, host.requests.size, "the host was read back again")
    }

    @Test
    fun `a radius changed mid-blur applies after it`() = withSnapshot { snapshot ->
        blur.isSuspending = true
        snapshot.capture(SIGMA)
        host.landNext()

        snapshot.reblur(OTHER_SIGMA)
        snapshot.reblur(LAST_SIGMA)
        blur.finishPending()
        blur.finishPending()

        assertEquals(listOf(SIGMA, LAST_SIGMA), blur.sigmas, "the radius in between was never wanted")
        assertEquals(LAST_SIGMA, assertIs<BlurredImage>(snapshot.image).sigma)
    }

    @Test
    fun `a radius changed during a failing capture reblurs the old one`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        val shown = host.landNext()

        snapshot.capture(SIGMA)
        snapshot.reblur(OTHER_SIGMA)
        host.fail()

        val image = assertIs<BlurredImage>(snapshot.image)
        assertSame(shown, image.capture)
        assertEquals(OTHER_SIGMA, image.sigma)
    }

    @Test
    fun `a radius that ran out of memory is blurred when set again`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.landNext()
        blur.runsOutOfMemory = true
        snapshot.reblur(OTHER_SIGMA)

        blur.runsOutOfMemory = false
        snapshot.reblur(OTHER_SIGMA)

        assertEquals(OTHER_SIGMA, assertIs<BlurredImage>(snapshot.image).sigma)
    }

    @Test
    fun `a radius changed during a blur running out of memory is still blurred`() = withSnapshot { snapshot ->
        blur.isSuspending = true
        snapshot.capture(SIGMA)
        host.landNext()

        snapshot.reblur(OTHER_SIGMA)
        blur.isSuspending = false
        blur.failPending()

        assertEquals(OTHER_SIGMA, assertIs<BlurredImage>(snapshot.image).sigma)
        assertEquals(UnderlaySource.Snapshot, snapshot.source)
    }

    @Test
    fun `a capture asked from a change report replaces the work reporting it`() = withSnapshot { snapshot ->
        blur.runsOutOfMemory = true
        snapshot.capture(SIGMA)
        host.landNext()
        blur.runsOutOfMemory = false
        onReport = { source -> if (source == UnderlaySource.Pending) snapshot.capture(OTHER_SIGMA) }

        snapshot.reblur(OTHER_SIGMA)

        assertEquals(listOf(SIGMA), blur.sigmas, "the replaced work went on")
        assertEquals(2, host.requests.size)
    }

    @Test
    fun `a capture asked during a reblur runs after it`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.landNext()
        blur.isSuspending = true

        snapshot.reblur(OTHER_SIGMA)
        snapshot.captureWhenIdle(OTHER_SIGMA)
        blur.finishPending()

        assertEquals(2, host.requests.size)
    }

    @Test
    fun `out of memory falls back or keeps the snapshot`() = withSnapshot { snapshot ->
        blur.runsOutOfMemory = true
        snapshot.capture(SIGMA)
        host.landNext()
        assertEquals(UnderlaySource.Fallback, snapshot.source)

        blur.runsOutOfMemory = false
        snapshot.capture(SIGMA)
        host.landNext()
        val shown = snapshot.image

        blur.runsOutOfMemory = true
        snapshot.capture(SIGMA)
        host.landNext()
        assertSame(shown, snapshot.image)
    }

    @Test
    fun `discard forgets a failure`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.fail()
        snapshot.captureWhenIdle(SIGMA)

        snapshot.discard()
        assertEquals(UnderlaySource.Pending, snapshot.source)
        assertEquals(1, blur.cacheClears)

        snapshot.capture(SIGMA)
        host.landNext()
        assertEquals(UnderlaySource.Snapshot, snapshot.source)
        assertEquals(3, host.requests.size)
    }

    @Test
    fun `a hidden host is captured once it shows`() = withSnapshot { snapshot ->
        host.access = HostAccess.Hidden
        snapshot.capture(SIGMA)
        snapshot.recheckHost()
        assertEquals(UnderlaySource.Pending, snapshot.source)
        assertTrue(host.requests.isEmpty(), "a hidden host was captured")

        host.access = HostAccess.Open
        snapshot.recheckHost()
        snapshot.recheckHost()
        host.landNext()
        snapshot.recheckHost()

        assertEquals(UnderlaySource.Snapshot, snapshot.source)
        assertEquals(1, host.requests.size, "one capture was owed")
    }

    @Test
    fun `a host hidden during a recapture keeps the snapshot and is captured later`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.landNext()
        val shown = snapshot.image

        snapshot.capture(SIGMA)
        host.closeDuringTheCapture(HostAccess.Hidden)
        assertSame(shown, snapshot.image)
        assertEquals(2, host.requests.size, "a hidden host was captured in a loop")

        host.access = HostAccess.Open
        snapshot.recheckHost()
        val fresh = host.landNext()

        assertSame(fresh, assertIs<BlurredImage>(snapshot.image).capture)
    }

    @Test
    fun `a radius changed while the host hides reblurs the old capture`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.landNext()

        snapshot.capture(SIGMA)
        snapshot.reblur(OTHER_SIGMA)
        host.closeDuringTheCapture(HostAccess.Hidden)

        assertEquals(OTHER_SIGMA, assertIs<BlurredImage>(snapshot.image).sigma)
    }

    @Test
    fun `a failed capture is not retried by the host drawing`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.fail()

        repeat(3) { snapshot.recheckHost() }

        assertEquals(1, host.requests.size)
        assertEquals(UnderlaySource.Fallback, snapshot.source)
    }

    @Test
    fun `a secure host falls back at once and is captured once it opens`() = withSnapshot { snapshot ->
        host.access = HostAccess.Forbidden
        snapshot.capture(SIGMA)
        repeat(3) { snapshot.recheckHost() }
        assertEquals(listOf(UnderlaySource.Fallback), reports, "a still secure host kept reporting")
        assertTrue(host.requests.isEmpty(), "a secure host was captured")

        host.access = HostAccess.Open
        snapshot.recheckHost()
        assertEquals(UnderlaySource.Fallback, snapshot.source, "what is on screen stays until a capture lands")
        host.landNext()

        assertEquals(UnderlaySource.Snapshot, snapshot.source)
    }

    @Test
    fun `a host turning secure takes the snapshot and its capture away`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.landNext()

        host.access = HostAccess.Forbidden
        snapshot.recheckHost()
        snapshot.reblur(OTHER_SIGMA)

        assertNull(snapshot.image)
        assertEquals(UnderlaySource.Fallback, snapshot.source)
        assertEquals(listOf(SIGMA), blur.sigmas, "the secure host was blurred again")
    }

    @Test
    fun `a refresh of a host already secure takes the snapshot away`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.landNext()

        host.access = HostAccess.Forbidden
        snapshot.capture(SIGMA)

        assertNull(snapshot.image)
        assertEquals(UnderlaySource.Fallback, reports.last())
    }

    @Test
    fun `a host turning secure during the capture or the blur never shows`() = withSnapshot { snapshot ->
        snapshot.capture(SIGMA)
        host.closeDuringTheCapture(HostAccess.Forbidden)
        assertEquals(UnderlaySource.Fallback, snapshot.source)

        host.access = HostAccess.Open
        snapshot.recheckHost()
        blur.isSuspending = true
        host.landNext()
        host.access = HostAccess.Forbidden
        blur.finishPending()

        assertNull(snapshot.image)
        assertEquals(UnderlaySource.Fallback, snapshot.source)
        assertFalse(UnderlaySource.Snapshot in reports)
    }

    @Test
    fun `discard forgets a capture waiting for the host`() = withSnapshot { snapshot ->
        host.access = HostAccess.Hidden
        snapshot.capture(SIGMA)

        snapshot.discard()
        host.access = HostAccess.Open
        snapshot.recheckHost()

        assertTrue(host.requests.isEmpty())
    }

    private fun withSnapshot(test: TestScope.(HostSnapshot) -> Unit) = runTest(UnconfinedTestDispatcher()) {
        lateinit var snapshot: HostSnapshot
        snapshot = HostSnapshot(host, blur, backgroundScope, onChange = {
            reports += snapshot.source
            onReport(snapshot.source)
        })
        test(snapshot)
    }

    private companion object {
        const val SIGMA = 4f
        const val OTHER_SIGMA = 6f
        const val LAST_SIGMA = 8f
    }
}
