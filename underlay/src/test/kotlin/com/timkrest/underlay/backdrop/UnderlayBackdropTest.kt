// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.backdrop

import com.timkrest.underlay.UnderlaySource
import com.timkrest.underlay.snapshot.HostAccess
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.HostSnapshot
import com.timkrest.underlay.snapshot.HostSnapshotFactory
import com.timkrest.underlay.testing.FakeHostCapture
import com.timkrest.underlay.testing.FakeHostWindowEvents
import com.timkrest.underlay.testing.FakeLiveHost
import com.timkrest.underlay.testing.FakeSnapshotBlur
import com.timkrest.underlay.testing.FakeSystemBlur
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class UnderlayBackdropTest {

    private val host = FakeHostCapture()
    private val blur = FakeSnapshotBlur()
    private val events = FakeHostWindowEvents()
    private val systemBlur = FakeSystemBlur(isEnabled = false)
    private val liveHost = FakeLiveHost(isDrawable = true)
    private var changes = 0
    private val reportedSources = mutableListOf<UnderlaySource>()
    private var liveHostDraws = 0
    private var hostDraws = 0
    private var onReport: () -> Unit = {}

    @Test
    fun `the system blur wins whenever it is on`() = withBackdrop(isSystemBlurOn = true) {
        start()

        assertEquals(UnderlaySource.SystemBlur, source)
        assertEquals(RADIUS_PX.toInt(), systemBlur.appliedRadiusPx)
        assertTrue(host.requests.isEmpty(), "nothing is captured under the system blur")
    }

    @Test
    fun `without system blur the snapshot gets a quarter of the sigma`() = withBackdrop {
        start()
        assertEquals(UnderlaySource.Pending, source)

        host.landNext()

        assertEquals(UnderlaySource.Snapshot, source)
        assertEquals(listOf(BlurRadius.ofPx(RADIUS_PX).snapshotSigma), blur.sigmas)
    }

    @Test
    fun `the snapshot takes over when the system stops blurring`() = withBackdrop(isSystemBlurOn = true) {
        start()

        systemBlur.switch(isEnabled = false)
        host.landNext()

        assertEquals(UnderlaySource.Snapshot, source)
        assertEquals(1, systemBlur.withdrawals, "the window flag was left behind")
    }

    @Test
    fun `a returning system blur drops the snapshot`() = withBackdrop {
        start()
        host.landNext()

        systemBlur.switch(isEnabled = true)

        assertEquals(UnderlaySource.SystemBlur, source)
        assertNull(image)
    }

    @Test
    fun `the same answer from the system changes nothing`() = withBackdrop {
        start()
        val reported = changes

        systemBlur.switch(isEnabled = false)

        assertEquals(1, host.requests.size, "the host was captured twice for the same answer")
        assertEquals(reported, changes)
    }

    @Test
    fun `a new radius reaches the window flag`() = withBackdrop(isSystemBlurOn = true) {
        start()

        setRadius(BlurRadius.ofPx(40f))

        assertEquals(40, systemBlur.appliedRadiusPx)
    }

    @Test
    fun `a new radius reblurs the snapshot`() = withBackdrop {
        start()
        host.landNext()

        setRadius(BlurRadius.ofPx(40f))

        assertEquals(BlurRadius.ofPx(40f).snapshotSigma, blur.sigmas.last())
    }

    @Test
    fun `a live snapshot follows host draws only while shown`() = withBackdrop {
        start(isLive = true)
        assertTrue(events.isFollowingDraws)

        systemBlur.switch(isEnabled = true)
        assertFalse(events.isFollowingDraws, "the system blur is live on its own")

        systemBlur.switch(isEnabled = false)
        setLive(false)
        assertFalse(events.isFollowingDraws)
    }

    @Test
    fun `a host draw waits for the capture in flight`() = withBackdrop {
        start(isLive = true)
        events.draw()
        events.draw()

        host.landNext()

        assertEquals(2, host.requests.size)
    }

    @Test
    fun `a resized host drops the snapshot`() = withBackdrop {
        start()
        host.landNext()

        events.resize()

        assertNull(image)
        assertEquals(UnderlaySource.Pending, source)
        assertEquals(2, host.requests.size)
    }

    @Test
    fun `release drops the window flag and the capture`() = withBackdrop {
        start()
        val reported = changes

        release()
        host.landNext()

        assertTrue(systemBlur.isReleased)
        assertTrue(events.isReleased)
        assertNull(image)
        assertEquals(reported, changes)
    }

    @Test
    fun `no host and no system blur means fallback`() = runTest(UnconfinedTestDispatcher()) {
        val backdrop = UnderlayBackdrop(
            systemBlur = null,
            snapshot = null,
            liveHost = null,
            hostEvents = null,
            onChange = {},
            onLiveHostDrawn = {},
            onHostDrawn = {},
        )

        backdrop.start(BlurRadius.ofPx(RADIUS_PX), isLive = true, BlurArea.BehindWindow)

        assertEquals(UnderlaySource.Fallback, backdrop.source)
    }

    @Test
    fun `with no host a stopped system blur falls back`() = runTest(UnconfinedTestDispatcher()) {
        systemBlur.isEnabled = true
        val backdrop = UnderlayBackdrop(
            systemBlur.factory,
            snapshot = null,
            liveHost = null,
            hostEvents = null,
            onChange = {},
            onLiveHostDrawn = {},
            onHostDrawn = {},
        )
        backdrop.start(BlurRadius.ofPx(RADIUS_PX), isLive = false, BlurArea.BehindWindow)

        systemBlur.switch(isEnabled = false)

        assertEquals(UnderlaySource.Fallback, backdrop.source)
    }

    @Test
    fun `before API 31 the host is captured at once`() = runTest(UnconfinedTestDispatcher()) {
        val backdrop = UnderlayBackdrop(
            systemBlur = null,
            snapshot(),
            liveHost = null,
            events.factory,
            onChange = {},
            onLiveHostDrawn = {},
            onHostDrawn = {},
        )

        backdrop.start(BlurRadius.ofPx(RADIUS_PX), isLive = false, BlurArea.BehindWindow)
        host.landNext()

        assertEquals(UnderlaySource.Snapshot, backdrop.source)
    }

    @Test
    fun `an uncoverable shape uses the snapshot`() = withBackdrop(isSystemBlurOn = true) {
        startShaped(BlurArea.SnapshotOnly)
        host.landNext()

        assertEquals(UnderlaySource.Snapshot, source)
        assertNull(systemBlur.appliedArea, "the system blur was asked for an area it cannot cover")
    }

    @Test
    fun `a window refusing the shape uses the snapshot`() = withBackdrop(isSystemBlurOn = true) {
        systemBlur.refusesUnderWindow = true

        startShaped(UNDER_WINDOW)
        host.landNext()

        assertEquals(UnderlaySource.Snapshot, source)
    }

    @Test
    fun `a shape that starts fitting gets the system blur`() = withBackdrop(isSystemBlurOn = true) {
        startShaped(BlurArea.SnapshotOnly)
        host.landNext()

        setArea(UNDER_WINDOW)

        assertEquals(UnderlaySource.SystemBlur, source)
        assertEquals(UNDER_WINDOW, systemBlur.appliedArea)
        assertNull(image)
    }

    @Test
    fun `a shape that stops fitting uses the snapshot`() = withBackdrop(isSystemBlurOn = true) {
        startShaped(UNDER_WINDOW)

        setArea(BlurArea.SnapshotOnly)
        host.landNext()

        assertEquals(UnderlaySource.Snapshot, source)
        assertEquals(1, systemBlur.withdrawals, "the window background blur was left behind")
    }

    @Test
    fun `a new corner radius reaches the window`() = withBackdrop(isSystemBlurOn = true) {
        startShaped(UNDER_WINDOW)

        setArea(BlurArea.UnderWindow(cornerRadiusPx = 8f))

        assertEquals(BlurArea.UnderWindow(cornerRadiusPx = 8f), systemBlur.appliedArea)
        assertTrue(host.requests.isEmpty(), "nothing is captured under the system blur")
    }

    @Test
    fun `a live underlay draws the host without capturing it`() = withLiveHost {
        start(isLive = true)

        assertEquals(UnderlaySource.Snapshot, source)
        assertSame(liveHost, image)
        assertTrue(host.requests.isEmpty(), "the live host was captured first")
    }

    @Test
    fun `a host draw redraws the live host instead of capturing`() = withLiveHost {
        start(isLive = true)

        events.draw()
        events.draw()

        assertEquals(2, liveHostDraws)
        assertTrue(host.requests.isEmpty(), "a host draw was captured")
    }

    @Test
    fun `only a host draw makes the live recording stale`() = withLiveHost {
        start(isLive = true)
        liveHost.isStale = false

        setRadius(BlurRadius.ofPx(40f))
        recheckHost()
        assertFalse(liveHost.isStale, "the host was recorded again without drawing")

        events.draw()
        assertTrue(liveHost.isStale)
    }

    @Test
    fun `going live again records the host draws missed in between`() = withLiveHost {
        start(isLive = true)
        setLive(false)
        liveHost.isStale = false

        setLive(true)

        assertTrue(liveHost.isStale)
    }

    @Test
    fun `a still underlay captures the host`() = withLiveHost {
        start(isLive = false)

        assertNotSame<HostImage?>(liveHost, image)
        assertEquals(UnderlaySource.Pending, source)
        assertEquals(1, host.requests.size)
    }

    @Test
    fun `a host with external content is captured on every draw`() = withLiveHost {
        events.showsExternalContent = true
        start(isLive = true)
        host.landNext()

        events.draw()

        assertNotSame<HostImage?>(liveHost, image)
        assertEquals(2, host.requests.size)
        assertEquals(0, liveHostDraws)
    }

    @Test
    fun `going live over external content retakes the snapshot`() = withLiveHost {
        events.showsExternalContent = true
        start(isLive = false)
        host.landNext()

        setLive(true)

        assertEquals(2, host.requests.size, "the outdated snapshot waits for a host draw")
    }

    @Test
    fun `external content appearing sends the host back to capturing`() = withLiveHost {
        start(isLive = true)

        events.showsExternalContent = true
        recheckHost()
        host.landNext()
        events.draw()

        assertNotSame<HostImage?>(liveHost, image)
        assertEquals(2, host.requests.size)
    }

    @Test
    fun `going still keeps the live host until the capture lands`() = withLiveHost {
        start(isLive = true)

        setLive(false)

        assertSame(liveHost, image)
        assertEquals(UnderlaySource.Snapshot, source)

        host.landNext()

        assertNotSame<HostImage?>(liveHost, image)
        assertEquals(UnderlaySource.Snapshot, source)
    }

    @Test
    fun `going live drops the capture`() = withLiveHost {
        start(isLive = false)
        host.landNext()

        setLive(true)

        assertSame(liveHost, image)
        assertEquals(UnderlaySource.Snapshot, source)
    }

    @Test
    fun `a host turning secure stops drawing it at once`() = withLiveHost {
        start(isLive = true)

        turnSecure()

        assertNotSame<HostImage?>(liveHost, image)
        assertEquals(UnderlaySource.Fallback, source)
        assertFalse(UnderlaySource.Pending in reportedSources)
    }

    @Test
    fun `starting over while live keeps drawing the host without a capture`() = withLiveHost {
        start(isLive = true)

        events.resize()

        assertSame(liveHost, image)
        assertEquals(UnderlaySource.Snapshot, source)
        assertTrue(host.requests.isEmpty(), "starting over captured the live host")
    }

    @Test
    fun `starting over during the hand-over waits for a fresh capture`() = withLiveHost {
        start(isLive = true)
        setLive(false)

        events.resize()

        assertNotSame<HostImage?>(liveHost, image)
        assertEquals(UnderlaySource.Pending, source)
        assertEquals(1, liveHost.discards)
    }

    @Test
    fun `a capture failing after going still falls back`() = withLiveHost {
        start(isLive = true)
        setLive(false)

        host.fail()

        assertNotSame<HostImage?>(liveHost, image)
        assertEquals(UnderlaySource.Fallback, source)
    }

    @Test
    fun `the live host keeps its recording until the capture takes over`() = withLiveHost {
        start(isLive = true)

        setLive(false)
        assertEquals(0, liveHost.discards)

        host.landNext()
        assertEquals(1, liveHost.discards)
    }

    @Test
    fun `handing the live host over to a capture never leaves the snapshot`() = withLiveHost {
        start(isLive = true)

        setLive(false)
        host.landNext()

        assertEquals(listOf(UnderlaySource.Snapshot), reportedSources.distinct())
    }

    @Test
    fun `going live over a capture never leaves the snapshot`() = withLiveHost {
        start(isLive = false)
        host.landNext()
        reportedSources.clear()

        setLive(true)

        assertEquals(listOf(UnderlaySource.Snapshot), reportedSources.distinct())
    }

    @Test
    fun `the system blur takes over from the live host`() = withLiveHost(isSystemBlurOn = true) {
        start(isLive = true)

        assertNotSame<HostImage?>(liveHost, image)
        assertEquals(UnderlaySource.SystemBlur, source)
    }

    @Test
    fun `a new radius redraws the live host`() = withLiveHost {
        start(isLive = true)
        val reported = changes

        setRadius(BlurRadius.ofPx(40f))

        assertEquals(BlurRadius.ofPx(40f).snapshotSigma, liveHost.sigma)
        assertEquals(reported + 1, changes)
        assertTrue(blur.sigmas.isEmpty(), "the live host was blurred on the CPU side")
    }

    @Test
    fun `a refresh leaves the live host alone`() = withLiveHost {
        start(isLive = true)

        recapture()

        assertTrue(host.requests.isEmpty(), "a refresh captured the live host")
    }

    @Test
    fun `a host turning secure during the hand-over falls back at once`() = withLiveHost {
        start(isLive = true)
        setLive(false)

        turnSecure()

        assertNotSame<HostImage?>(liveHost, image)
        assertEquals(listOf(UnderlaySource.Snapshot, UnderlaySource.Fallback), reportedSources.distinct())
    }

    @Test
    fun `a hidden live host stays the source until it shows again`() = withLiveHost {
        start(isLive = true)

        liveHost.isHidden = true
        liveHost.isDrawable = false
        recheckHost()
        liveHost.isHidden = false
        liveHost.isDrawable = true
        recheckHost()

        assertEquals(listOf(UnderlaySource.Snapshot), reportedSources)
        assertTrue(host.requests.isEmpty(), "a host in the background was captured")
    }

    @Test
    fun `a live host hidden during a hand over is drawn until the capture lands`() = withLiveHost {
        start(isLive = true)
        setLive(false)

        liveHost.isHidden = true
        liveHost.isDrawable = false
        recheckHost()

        assertSame(liveHost, image)
        assertEquals(listOf(UnderlaySource.Snapshot), reportedSources.distinct())
    }

    @Test
    fun `a live host no longer secure is drawn again`() = withLiveHost {
        start(isLive = true)
        turnSecure()

        host.access = HostAccess.Open
        liveHost.isDrawable = true
        recheckHost()

        assertSame(liveHost, image)
        assertEquals(UnderlaySource.Snapshot, source)
    }

    @Test
    fun `system blur stopping over a hidden host captures it once it shows`() = withBackdrop(isSystemBlurOn = true) {
        start()
        host.access = HostAccess.Hidden
        systemBlur.switch(isEnabled = false)
        assertEquals(UnderlaySource.Pending, source)

        host.access = HostAccess.Open
        recheckHost()
        host.landNext()

        assertEquals(UnderlaySource.Snapshot, source)
    }

    @Test
    fun `a returning system blur forgets the capture waiting for the host`() = withBackdrop {
        host.access = HostAccess.Hidden
        start()
        systemBlur.switch(isEnabled = true)

        host.access = HostAccess.Open
        recheckHost()

        assertTrue(host.requests.isEmpty(), "the host was captured under the system blur")
    }

    @Test
    fun `a resize of a hidden host is captured once it shows`() = withBackdrop {
        start()
        host.landNext()
        host.access = HostAccess.Hidden
        events.resize()
        assertNull(image)

        host.access = HostAccess.Open
        recheckHost()
        host.landNext()

        assertEquals(UnderlaySource.Snapshot, source)
    }

    @Test
    fun `releasing from a report ends the reports`() = withBackdrop {
        onReport = { release() }
        host.access = HostAccess.Forbidden

        start()

        assertEquals(listOf(UnderlaySource.Fallback), reportedSources)
    }

    @Test
    fun `release lets go of the live host`() = withLiveHost {
        start(isLive = true)

        release()

        assertEquals(1, liveHost.discards)
    }

    private fun UnderlayBackdrop.turnSecure() {
        host.access = HostAccess.Forbidden
        liveHost.isDrawable = false
        recheckHost()
    }

    private fun UnderlayBackdrop.startShaped(area: BlurArea) = start(BlurRadius.ofPx(RADIUS_PX), isLive = false, area)

    private fun UnderlayBackdrop.start(isLive: Boolean = false) = start(BlurRadius.ofPx(RADIUS_PX), isLive, BlurArea.BehindWindow)

    @Test
    fun `a measured underlay follows the host under the system blur`() = withBackdrop(isSystemBlurOn = true) {
        start()
        assertFalse(events.isFollowingDraws)

        setMeasured(true)
        events.draw()

        assertEquals(1, hostDraws)
        assertTrue(host.requests.isEmpty(), "a host draw under the system blur took a snapshot")

        setMeasured(false)
        assertFalse(events.isFollowingDraws)
    }

    @Test
    fun `a measured still snapshot leaves the host draws alone`() = withBackdrop {
        start()
        host.landNext()

        setMeasured(true)

        assertFalse(events.isFollowingDraws)
    }

    @Test
    fun `the pixels of a snapshot are the ones it was blurred from`() = withBackdrop {
        start()
        assertNull(hostPixels(), "there was nothing to measure before the capture")
        val capture = host.landNext()

        assertSame(capture, hostPixels())
        assertEquals(1, host.requests.size, "the host was captured again to be measured")
    }

    private fun withBackdrop(isSystemBlurOn: Boolean = false, test: suspend UnderlayBackdrop.() -> Unit) =
        withBackdrop(isSystemBlurOn, liveHost = null, test)

    private fun withLiveHost(isSystemBlurOn: Boolean = false, test: suspend UnderlayBackdrop.() -> Unit) =
        withBackdrop(isSystemBlurOn, liveHost, test)

    private fun withBackdrop(isSystemBlurOn: Boolean, liveHost: FakeLiveHost?, test: suspend UnderlayBackdrop.() -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            systemBlur.isEnabled = isSystemBlurOn
            lateinit var backdrop: UnderlayBackdrop
            backdrop = UnderlayBackdrop(
                systemBlur.factory,
                snapshot(),
                liveHost,
                events.factory,
                onChange = {
                    changes++
                    reportedSources += backdrop.source
                    onReport()
                },
                onLiveHostDrawn = { liveHostDraws++ },
                onHostDrawn = { hostDraws++ },
            )
            backdrop.test()
        }

    private fun TestScope.snapshot(): HostSnapshotFactory = { onChange -> HostSnapshot(host, blur, backgroundScope, onChange) }

    private companion object {
        const val RADIUS_PX = 16f
        val UNDER_WINDOW = BlurArea.UnderWindow(cornerRadiusPx = 24f)
    }
}
