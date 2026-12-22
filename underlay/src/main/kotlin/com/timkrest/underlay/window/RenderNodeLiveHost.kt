// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RenderNode
import android.os.Build
import android.view.View
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.compose.ui.unit.IntOffset
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.blur.BlurredNode
import com.timkrest.underlay.snapshot.CaptureScale
import com.timkrest.underlay.snapshot.LiveHost
import kotlin.math.ceil

private const val HOST_PIXELS_PER_NODE_PIXEL = CaptureScale.DOWNSCALE
private const val BLUR_REACH_IN_SIGMAS = 3f

internal fun liveHostOrNull(host: Window?, overlay: View, mayShowHost: () -> Boolean): LiveHost? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || host == null || !overlay.isHardwareAccelerated) return null

    return RenderNodeLiveHost(host.decorView, mayShowHost)
}

@RequiresApi(Build.VERSION_CODES.S)
private class RenderNodeLiveHost(private val decorView: View, private val mayShowHost: () -> Boolean) : LiveHost {

    private val hostContent = RenderNode("UnderlayHostContent")
    private val blurredHost = BlurredNode()
    private val regionUnderOverlay = Rect()
    private var isStale = true

    override val isDrawable: Boolean get() = mayShowHost() && decorView.isDrawable()

    override fun markStale() {
        isStale = true
    }

    override fun draw(
        canvas: Canvas,
        area: Rect,
        clip: Path?,
        originInHost: IntOffset,
        radius: BlurRadius,
        colorFilter: ColorFilter?,
        alpha: Int,
    ) {
        val hostHasUndrawnChanges = decorView.isDirty
        if (hostHasUndrawnChanges) {
            decorView.invalidate()
        } else if (isStale || !hostContent.hasDisplayList()) {
            recordHostContent()
        }
        if (!hostContent.hasDisplayList() || !placeRegionUnder(area, originInHost, radius)) return

        if (isStale || !blurredHost.isRecordedOver(regionUnderOverlay)) {
            blurredHost.record(regionUnderOverlay) { drawRenderNode(hostContent) }
        }
        isStale = false
        blurredHost.setEffect(radius.snapshotSigma, colorFilter)
        blurredHost.draw(canvas, area, clip, originInHost, alpha)
    }

    override fun discard() {
        blurredHost.discard()
        hostContent.discardDisplayList()
    }

    private fun recordHostContent() {
        val width = CaptureScale.snapshotCeil(decorView.width)
        val height = CaptureScale.snapshotCeil(decorView.height)
        hostContent.setPosition(0, 0, width, height)

        val recording = hostContent.beginRecording(width, height)
        recording.scale(1f / HOST_PIXELS_PER_NODE_PIXEL, 1f / HOST_PIXELS_PER_NODE_PIXEL)
        decorView.draw(recording)
        hostContent.endRecording()
    }

    private fun placeRegionUnder(area: Rect, originInHost: IntOffset, radius: BlurRadius): Boolean {
        val reach = ceil(radius.snapshotSigma * BLUR_REACH_IN_SIGMAS).toInt()
        regionUnderOverlay.set(
            (originInHost.x + area.left).floorDiv(HOST_PIXELS_PER_NODE_PIXEL) - reach,
            (originInHost.y + area.top).floorDiv(HOST_PIXELS_PER_NODE_PIXEL) - reach,
            (originInHost.x + area.right).ceilDiv(HOST_PIXELS_PER_NODE_PIXEL) + reach,
            (originInHost.y + area.bottom).ceilDiv(HOST_PIXELS_PER_NODE_PIXEL) + reach,
        )
        return regionUnderOverlay.intersect(0, 0, hostContent.width, hostContent.height)
    }
}

private fun Int.ceilDiv(divisor: Int): Int = -(-this).floorDiv(divisor)
