// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.compose.ui.unit.IntOffset
import androidx.core.graphics.withClip
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.blur.OPAQUE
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
    private val blurredHost = RenderNode("UnderlayBlurredHost")
    private val blurredRegion = Rect()
    private var effectRadius = BlurRadius.None
    private var effectColorFilter: ColorFilter? = null

    override val isDrawable: Boolean get() = mayShowHost() && decorView.isDrawable()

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
        if (hostHasUndrawnChanges) decorView.invalidate() else recordHostContent()
        if (!hostContent.hasDisplayList() || !placeBlurredRegionUnder(area, originInHost, radius)) return

        recordBlurredHost(radius, colorFilter, alpha)
        canvas.withClip(area) {
            if (clip != null) clipPath(clip)
            translate(-originInHost.x.toFloat(), -originInHost.y.toFloat())
            scale(HOST_PIXELS_PER_NODE_PIXEL.toFloat(), HOST_PIXELS_PER_NODE_PIXEL.toFloat())
            drawRenderNode(blurredHost)
        }
    }

    override fun discard() {
        blurredHost.discardDisplayList()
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

    private fun placeBlurredRegionUnder(area: Rect, originInHost: IntOffset, radius: BlurRadius): Boolean {
        val reach = ceil(radius.snapshotSigma * BLUR_REACH_IN_SIGMAS).toInt()
        blurredRegion.set(
            (originInHost.x + area.left).floorDiv(HOST_PIXELS_PER_NODE_PIXEL) - reach,
            (originInHost.y + area.top).floorDiv(HOST_PIXELS_PER_NODE_PIXEL) - reach,
            (originInHost.x + area.right).ceilDiv(HOST_PIXELS_PER_NODE_PIXEL) + reach,
            (originInHost.y + area.bottom).ceilDiv(HOST_PIXELS_PER_NODE_PIXEL) + reach,
        )
        if (!blurredRegion.intersect(0, 0, hostContent.width, hostContent.height)) return false

        blurredHost.setPosition(blurredRegion)
        return true
    }

    private fun recordBlurredHost(radius: BlurRadius, colorFilter: ColorFilter?, alpha: Int) {
        if (radius != effectRadius || colorFilter !== effectColorFilter) {
            effectRadius = radius
            effectColorFilter = colorFilter
            blurredHost.setRenderEffect(effectOf(radius, colorFilter))
        }
        blurredHost.setAlpha(alpha / OPAQUE.toFloat())
        val recording = blurredHost.beginRecording()
        recording.translate(-blurredRegion.left.toFloat(), -blurredRegion.top.toFloat())
        recording.drawRenderNode(hostContent)
        blurredHost.endRecording()
    }

    private fun effectOf(radius: BlurRadius, colorFilter: ColorFilter?): RenderEffect? {
        val radiusPx = radius.snapshotPx
        val blur = if (radiusPx > 0f) RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP) else null

        return when {
            colorFilter == null -> blur
            blur == null -> RenderEffect.createColorFilterEffect(colorFilter)
            else -> RenderEffect.createColorFilterEffect(colorFilter, blur)
        }
    }
}

private fun Int.ceilDiv(divisor: Int): Int = -(-this).floorDiv(divisor)
