// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.backdrop

import androidx.compose.ui.graphics.ImageBitmap
import com.timkrest.underlay.UnderlaySource
import com.timkrest.underlay.showsHost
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
    private val onHostDrawn: () -> Unit,
) {

    private enum class Stage(val isOnHost: Boolean, val drawsHostLive: Boolean) {
        Idle(isOnHost = false, drawsHostLive = false),
        SystemBlur(isOnHost = false, drawsHostLive = false),
        Captured(isOnHost = true, drawsHostLive = false),
        Live(isOnHost = true, drawsHostLive = true),
        LiveUntilCaptured(isOnHost = true, drawsHostLive = true),
        Released(isOnHost = false, drawsHostLive = false),
    }

    private var stage = Stage.Idle
    private var area: BlurArea = BlurArea.BehindWindow
    private var isLive = false
    private var isMeasured = false
    private var radius = BlurRadius.None

    private val systemBlur = systemBlur?.invoke(::climbLadder)
    private val snapshot = snapshot?.invoke(::onSnapshotChange)
    private val hostEvents = hostEvents?.invoke(::startOver, ::followHost)

    val image: HostImage? get() = if (stage.drawsHostLive) liveHost else snapshot?.image

    val source: UnderlaySource
        get() = when {
            stage == Stage.SystemBlur -> UnderlaySource.SystemBlur
            snapshot == null -> UnderlaySource.Fallback
            stage.drawsHostLive -> UnderlaySource.Snapshot
            else -> snapshot.source
        }

    private val isOnCapture: Boolean get() = stage.isOnHost && stage != Stage.Live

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
        if (isLive == this.isLive) return

        this.isLive = isLive
        followHostDraws()
        recheckLiveHost()
        if (isLive) catchUpWithHost()
    }

    fun setMeasured(isMeasured: Boolean) {
        this.isMeasured = isMeasured
        followHostDraws()
    }

    suspend fun hostPixels(): ImageBitmap? = if (source.showsHost) snapshot?.pixels() else null

    fun setRadius(radius: BlurRadius) {
        useRadius(radius)
        if (stage == Stage.SystemBlur) return climbLadder()

        snapshot?.reblur(radius.snapshotSigma)
        if (stage.drawsHostLive) notifyChange()
    }

    fun recheckHost() {
        recheckLiveHost()
        if (isOnCapture) snapshot?.recheckHost()
    }

    fun reassertSystemBlur() {
        if (stage == Stage.SystemBlur) climbLadder()
    }

    fun recapture() {
        if (isOnCapture) snapshot?.capture(radius.snapshotSigma)
    }

    private fun startOver() {
        if (!stage.isOnHost) return

        if (stage == Stage.LiveUntilCaptured) drawHostCaptured()
        snapshot?.discard()
        recapture()
        notifyChange()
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
        notifyChange()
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

    private fun followHost() {
        if (stage == Stage.Live) {
            liveHost?.markStale()
            liveHost?.recordIfMissing()
            onLiveHostDrawn()
        } else {
            catchUpWithHost()
        }
        onHostDrawn()
    }

    private fun catchUpWithHost() {
        if (isOnCapture) snapshot?.captureWhenIdle(radius.snapshotSigma)
    }

    private fun onSnapshotChange() {
        val isHandOverDone = stage == Stage.LiveUntilCaptured && snapshot?.source != UnderlaySource.Pending
        if (isHandOverDone) drawHostCaptured()
        notifyChange()
    }

    private fun notifyChange() {
        if (stage != Stage.Released) onChange()
    }

    private fun recheckLiveHost() {
        val keepsHiddenHost = stage.drawsHostLive && liveHost?.isHidden == true
        if (!stage.isOnHost || keepsHiddenHost) return

        val canDraw = canDrawHostLive()
        when {
            canDraw && stage != Stage.Live -> drawHostLive()
            !canDraw && stage == Stage.Live -> handOverToCapture()
            stage == Stage.LiveUntilCaptured && liveHost?.isDrawable == false -> {
                drawHostCaptured()
                snapshot?.recheckHost()
            }
            else -> return
        }
        notifyChange()
    }

    private fun canDrawHostLive(): Boolean =
        isLive && liveHost?.isDrawable == true && hostEvents?.showsExternalContent == false

    private fun drawHostLive() {
        stage = Stage.Live
        liveHost?.markStale()
        snapshot?.discard()
    }

    private fun handOverToCapture() {
        if (liveHost?.isDrawable == true) stage = Stage.LiveUntilCaptured else drawHostCaptured()
        recapture()
    }

    private fun drawHostCaptured() {
        stage = Stage.Captured
        liveHost?.discard()
    }

    private fun followHostDraws() {
        val isMeasuredUnderSystemBlur = isMeasured && stage == Stage.SystemBlur
        hostEvents?.followDraws((isLive && stage.isOnHost) || isMeasuredUnderSystemBlur)
    }
}
