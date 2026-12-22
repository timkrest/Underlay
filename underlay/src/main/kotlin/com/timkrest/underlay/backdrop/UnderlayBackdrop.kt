// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.backdrop

import com.timkrest.underlay.UnderlaySource
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.HostSnapshotFactory
import com.timkrest.underlay.snapshot.LiveHost

internal class UnderlayBackdrop(
    systemBlur: SystemBlurFactory?,
    snapshot: HostSnapshotFactory?,
    private val liveHost: LiveHost?,
    hostEvents: HostWindowEventsFactory?,
    private val onChange: () -> Unit,
    private val onLiveHostDrawn: () -> Unit,
) {

    private enum class Rung { SystemBlur, Snapshot }

    private enum class HostDrawing { Captured, Live, LiveUntilCaptured }

    private var rung: Rung? = null
    private var hostDrawing = HostDrawing.Captured
    private var area: BlurArea = BlurArea.BehindWindow
    private var isLive = false
    private var isReleased = false

    var radius = BlurRadius.None
        private set

    private val systemBlur = systemBlur?.invoke(::climbLadder)
    private val snapshot = snapshot?.invoke(::onSnapshotChange)
    private val hostEvents = hostEvents?.invoke(::startOver, ::onHostDrawn)

    val image: HostImage? get() = snapshot?.image

    val liveHostToDraw: LiveHost? get() = liveHost?.takeIf { drawsHostLive }

    val source: UnderlaySource
        get() = when {
            rung == Rung.SystemBlur -> UnderlaySource.SystemBlur
            snapshot == null -> UnderlaySource.Fallback
            drawsHostLive -> UnderlaySource.Snapshot
            else -> snapshot.source
        }

    private val drawsHostLive: Boolean
        get() = when (hostDrawing) {
            HostDrawing.Captured -> false
            HostDrawing.Live -> true
            HostDrawing.LiveUntilCaptured -> liveHost?.isDrawable == true
        }

    fun start(radius: BlurRadius, isLive: Boolean, area: BlurArea) {
        this.radius = radius
        this.isLive = isLive
        this.area = area
        climbLadder()
    }

    fun setArea(area: BlurArea) {
        if (area == this.area) return

        this.area = area
        climbLadder()
    }

    fun setLive(isLive: Boolean) {
        this.isLive = isLive
        followHostDraws()
        recheckLiveHost()
    }

    fun setRadius(radius: BlurRadius) {
        this.radius = radius
        if (rung == Rung.SystemBlur) return climbLadder()

        snapshot?.reblur(radius.snapshotSigma)
        if (drawsHostLive) onChange()
    }

    fun recheckLiveHost() {
        if (isReleased || rung != Rung.Snapshot) return

        val canDraw = canDrawHostLive()
        if (canDraw == (hostDrawing == HostDrawing.Live)) return

        if (canDraw) drawHostLive() else handOverToCapture()
        onChange()
    }

    fun reassertSystemBlur() {
        if (rung == Rung.SystemBlur) climbLadder()
    }

    fun recapture() {
        if (rung == Rung.SystemBlur || hostDrawing == HostDrawing.Live) return

        snapshot?.capture(radius.snapshotSigma)
    }

    fun startOver() {
        if (isReleased) return

        if (hostDrawing == HostDrawing.LiveUntilCaptured) drawHostCaptured()
        snapshot?.discard()
        recapture()
        onChange()
    }

    fun release() {
        isReleased = true
        hostEvents?.release()
        systemBlur?.release()
        snapshot?.discard()
        liveHost?.discard()
    }

    private fun climbLadder() {
        if (isReleased) return

        val reached = if (systemBlur?.request(radius.windowPx, area) == true) Rung.SystemBlur else Rung.Snapshot
        if (reached == rung) return

        rung = reached
        if (canDrawHostLive()) hostDrawing = HostDrawing.Live else drawHostCaptured()
        when (reached) {
            Rung.SystemBlur -> snapshot?.discard()
            Rung.Snapshot -> {
                systemBlur?.withdraw()
                if (hostDrawing == HostDrawing.Captured) snapshot?.capture(radius.snapshotSigma)
            }
        }
        followHostDraws()
        onChange()
    }

    private fun onHostDrawn() {
        if (isReleased) return

        if (hostDrawing != HostDrawing.Live) {
            snapshot?.captureWhenIdle(radius.snapshotSigma)
            return
        }

        liveHost?.markStale()
        onLiveHostDrawn()
    }

    private fun onSnapshotChange() {
        val isHandOverDone = hostDrawing == HostDrawing.LiveUntilCaptured && snapshot?.source != UnderlaySource.Pending
        if (isHandOverDone) drawHostCaptured()
        onChange()
    }

    private fun canDrawHostLive(): Boolean =
        isLive &&
            rung == Rung.Snapshot &&
            liveHost?.isDrawable == true &&
            hostEvents?.showsExternalContent == false

    private fun drawHostLive() {
        hostDrawing = HostDrawing.Live
        liveHost?.markStale()
        snapshot?.discard()
    }

    private fun handOverToCapture() {
        hostDrawing = HostDrawing.LiveUntilCaptured
        snapshot?.capture(radius.snapshotSigma)
    }

    private fun drawHostCaptured() {
        hostDrawing = HostDrawing.Captured
        liveHost?.discard()
    }

    private fun followHostDraws() {
        hostEvents?.followDraws(isLive && snapshot != null && rung == Rung.Snapshot)
    }
}
