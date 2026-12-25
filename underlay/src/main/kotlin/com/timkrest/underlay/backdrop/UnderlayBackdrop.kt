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

    private enum class Stage(val isOnHost: Boolean) {
        Idle(isOnHost = false),
        SystemBlur(isOnHost = false),
        Captured(isOnHost = true),
        Live(isOnHost = true),
        LiveUntilCaptured(isOnHost = true),
        Released(isOnHost = false),
    }

    private var stage = Stage.Idle
    private var area: BlurArea = BlurArea.BehindWindow
    private var isLive = false
    private var radius = BlurRadius.None

    private val systemBlur = systemBlur?.invoke(::climbLadder)
    private val snapshot = snapshot?.invoke(::onSnapshotChange)
    private val hostEvents = hostEvents?.invoke(::startOver, ::onHostDrawn)

    val image: HostImage? get() = if (drawsHostLive) liveHost else snapshot?.image

    val source: UnderlaySource
        get() = when {
            stage == Stage.SystemBlur -> UnderlaySource.SystemBlur
            snapshot == null -> UnderlaySource.Fallback
            drawsHostLive -> UnderlaySource.Snapshot
            else -> snapshot.source
        }

    private val drawsHostLive: Boolean
        get() = stage == Stage.Live || (stage == Stage.LiveUntilCaptured && liveHost?.isDrawable == true)

    fun start(radius: BlurRadius, isLive: Boolean, area: BlurArea) {
        useRadius(radius)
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
        useRadius(radius)
        if (stage == Stage.SystemBlur) return climbLadder()

        snapshot?.reblur(radius.snapshotSigma)
        if (drawsHostLive) onChange()
    }

    fun recheckLiveHost() {
        if (!stage.isOnHost) return

        val canDraw = canDrawHostLive()
        if (canDraw == (stage == Stage.Live)) return

        if (canDraw) drawHostLive() else handOverToCapture()
        onChange()
    }

    fun reassertSystemBlur() {
        if (stage == Stage.SystemBlur) climbLadder()
    }

    fun recapture() {
        if (stage.isOnHost && stage != Stage.Live) snapshot?.capture(radius.snapshotSigma)
    }

    fun startOver() {
        if (!stage.isOnHost) return

        if (stage == Stage.LiveUntilCaptured) drawHostCaptured()
        snapshot?.discard()
        recapture()
        onChange()
    }

    fun release() {
        stage = Stage.Released
        hostEvents?.release()
        systemBlur?.release()
        snapshot?.discard()
        liveHost?.discard()
    }

    private fun useRadius(radius: BlurRadius) {
        this.radius = radius
        liveHost?.sigma = radius.snapshotSigma
    }

    private fun climbLadder() {
        if (stage == Stage.Released) return

        val isGranted = systemBlur?.request(radius.windowPx, area) == true
        val isStanding = if (isGranted) stage == Stage.SystemBlur else stage.isOnHost
        if (isStanding) return

        if (isGranted) climbToSystemBlur() else descendToHost()
        followHostDraws()
        onChange()
    }

    private fun climbToSystemBlur() {
        stage = Stage.SystemBlur
        snapshot?.discard()
        liveHost?.discard()
    }

    private fun descendToHost() {
        systemBlur?.withdraw()
        if (canDrawHostLive()) {
            stage = Stage.Live
        } else {
            stage = Stage.Captured
            recapture()
        }
    }

    private fun onHostDrawn() {
        if (stage == Stage.Live) {
            liveHost?.markStale()
            onLiveHostDrawn()
        } else if (stage.isOnHost) {
            snapshot?.captureWhenIdle(radius.snapshotSigma)
        }
    }

    private fun onSnapshotChange() {
        val isHandOverDone = stage == Stage.LiveUntilCaptured && snapshot?.source != UnderlaySource.Pending
        if (isHandOverDone) drawHostCaptured()
        onChange()
    }

    private fun canDrawHostLive(): Boolean =
        isLive && liveHost?.isDrawable == true && hostEvents?.showsExternalContent == false

    private fun drawHostLive() {
        stage = Stage.Live
        liveHost?.markStale()
        snapshot?.discard()
    }

    private fun handOverToCapture() {
        stage = Stage.LiveUntilCaptured
        recapture()
    }

    private fun drawHostCaptured() {
        stage = Stage.Captured
        liveHost?.discard()
    }

    private fun followHostDraws() {
        hostEvents?.followDraws(isLive && stage.isOnHost)
    }
}
