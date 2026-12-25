// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Rect
import android.graphics.RenderNode
import android.os.Build
import android.view.View
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.compose.ui.unit.IntOffset
import androidx.core.view.ancestors
import com.timkrest.underlay.blur.BlurredNode
import com.timkrest.underlay.snapshot.CaptureScale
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
    private var isStale = true

    override var sigma = 0f

    override val isDrawable: Boolean get() = mayShowHost() && decorView.isDrawable() && overlay.isDrawnOnTheGpu()

    override fun markStale() {
        isStale = true
    }

    override fun draw(canvas: Canvas, area: Rect, originInHost: IntOffset, colorFilter: ColorFilter?, alpha: Int) {
        if (!canvas.isHardwareAccelerated) return

        val hostHasUndrawnChanges = decorView.isDirty
        val isRecordingDue = !hasRecordedWholeHost() || (isStale && !hostHasUndrawnChanges)
        if (isRecordingDue && !decorView.isLayoutRequested) recordHostContent()
        if (hostHasUndrawnChanges) decorView.invalidate()

        val originInDecorView = originInHost - decorView.topLeftInWindow()
        if (!hostContent.hasDisplayList() || !placeRegionUnder(area, originInDecorView)) return

        if (isStale || !blurredHost.isRecordedOver(regionUnderOverlay)) {
            blurredHost.record(regionUnderOverlay) { drawRenderNode(hostContent) }
        }
        isStale = false
        blurredHost.setEffect(sigma, colorFilter)
        blurredHost.draw(canvas, originInDecorView, alpha)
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

    private fun placeRegionUnder(area: Rect, originInDecorView: IntOffset): Boolean {
        val reach = ceil(sigma * BLUR_REACH_IN_SIGMAS).toInt()
        regionUnderOverlay.set(
            CaptureScale.snapshotFloor(originInDecorView.x + area.left) - reach,
            CaptureScale.snapshotFloor(originInDecorView.y + area.top) - reach,
            CaptureScale.snapshotCeil(originInDecorView.x + area.right) + reach,
            CaptureScale.snapshotCeil(originInDecorView.y + area.bottom) + reach,
        )
        return regionUnderOverlay.intersect(0, 0, hostContent.width, hostContent.height)
    }
}

private fun View.isDrawnOnTheGpu(): Boolean =
    isHardwareAccelerated && !hasSoftwareLayer && ancestors.none { it is View && it.hasSoftwareLayer }

private val View.hasSoftwareLayer: Boolean get() = layerType == View.LAYER_TYPE_SOFTWARE
