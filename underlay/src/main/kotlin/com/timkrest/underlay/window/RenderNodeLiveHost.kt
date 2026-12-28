// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RenderNode
import android.os.Build
import android.view.View
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.core.graphics.withMatrix
import com.timkrest.underlay.blur.BlurredNode
import com.timkrest.underlay.snapshot.CaptureScale
import com.timkrest.underlay.snapshot.HostColors
import com.timkrest.underlay.snapshot.LiveHost
import kotlin.math.ceil

private const val BLUR_REACH_IN_SIGMAS = 3f

internal fun liveHostOrNull(host: Window?, overlay: View, mayShowHost: () -> Boolean): LiveHost? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || host == null) return null

    return RenderNodeLiveHost(host.decorView, overlay, mayShowHost)
}

@RequiresApi(Build.VERSION_CODES.S)
private class RenderNodeLiveHost(
    private val decorView: View,
    private val overlay: View,
    private val mayShowHost: () -> Boolean,
) : LiveHost {

    private val hostContent = RenderNode("UnderlayHostContent")
    private val blurredHost = BlurredNode()
    private val regionUnderOverlay = Rect()
    private var hostFrame = 0
    private var drawnHostFrame: Int? = null

    override var sigma = 0f

    override val isDrawable: Boolean get() = mayShowHost() && decorView.isDrawable() && overlay.isDrawnOnTheGpu()

    override val isHidden: Boolean get() = mayShowHost() && !decorView.isDrawable()

    override fun markStale() {
        hostFrame++
    }

    override fun draw(canvas: Canvas, area: Rect, colors: HostColors, alpha: Int) {
        if (!canvas.isHardwareAccelerated) return

        catchUpWithHost()

        val toWindow = decorView.matrixToScreen().fromScreenTo(decorView)
        val fromWindow = toWindow.inverseOrNull() ?: return
        if (!hostContent.hasDisplayList() || !placeRegionUnder(fromWindow.mappedOut(area))) return

        blurredHost.recordIfNew(hostFrame, regionUnderOverlay) { drawRenderNode(hostContent) }
        blurredHost.setEffect(sigma, colors)
        canvas.withMatrix(toWindow) { blurredHost.draw(this, alpha) }
    }

    override fun recordIfMissing() {
        if (hasRecordedWholeHost()) return

        recordHostContent()
        decorView.invalidate()
    }

    override fun discard() {
        blurredHost.discard()
        hostContent.discardDisplayList()
    }

    private fun catchUpWithHost() {
        val hostHasUndrawnChanges = decorView.isDirty
        val isRecordingDue = !hasRecordedWholeHost() || (drawnHostFrame != hostFrame && !hostHasUndrawnChanges)
        if (isRecordingDue && !decorView.isLayoutRequested) recordHostContent()
        if (hostHasUndrawnChanges) decorView.invalidate()
        drawnHostFrame = hostFrame
    }

    private fun hasRecordedWholeHost(): Boolean = hostContent.hasDisplayList() &&
        hostContent.width == CaptureScale.snapshotCeil(decorView.width) &&
        hostContent.height == CaptureScale.snapshotCeil(decorView.height)

    private fun recordHostContent() {
        val width = CaptureScale.snapshotCeil(decorView.width)
        val height = CaptureScale.snapshotCeil(decorView.height)
        hostContent.setPosition(0, 0, width, height)

        val recording = hostContent.beginRecording(width, height)
        recording.scale(1f / CaptureScale.DOWNSCALE, 1f / CaptureScale.DOWNSCALE)
        decorView.draw(recording)
        hostContent.endRecording()
    }

    private fun placeRegionUnder(areaInDecorView: Rect): Boolean {
        val reach = ceil(sigma * BLUR_REACH_IN_SIGMAS).toInt()
        regionUnderOverlay.set(
            CaptureScale.snapshotFloor(areaInDecorView.left) - reach,
            CaptureScale.snapshotFloor(areaInDecorView.top) - reach,
            CaptureScale.snapshotCeil(areaInDecorView.right) + reach,
            CaptureScale.snapshotCeil(areaInDecorView.bottom) + reach,
        )
        return regionUnderOverlay.intersect(0, 0, hostContent.width, hostContent.height)
    }
}
