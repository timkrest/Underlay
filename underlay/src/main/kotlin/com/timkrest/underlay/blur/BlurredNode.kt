// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.RecordingCanvas
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.unit.IntOffset
import androidx.core.graphics.withClip
import com.timkrest.underlay.snapshot.CaptureScale

private const val HOST_PIXELS_PER_NODE_PIXEL = CaptureScale.DOWNSCALE.toFloat()

@RequiresApi(Build.VERSION_CODES.S)
internal class BlurredNode {

    private val node = RenderNode("UnderlayBlurredHost")
    private var sigma = 0f
    private var colorFilter: ColorFilter? = null
    private var isEffectOfOldContent = false

    fun isRecordedOver(region: Rect): Boolean = node.hasDisplayList() &&
        node.left == region.left &&
        node.top == region.top &&
        node.right == region.right &&
        node.bottom == region.bottom

    fun record(region: Rect, drawHost: RecordingCanvas.() -> Unit) {
        node.setPosition(region)

        val recording = node.beginRecording()
        recording.translate(-region.left.toFloat(), -region.top.toFloat())
        recording.drawHost()
        node.endRecording()
        isEffectOfOldContent = true
    }

    fun setEffect(sigma: Float, colorFilter: ColorFilter?) {
        if (!isEffectOfOldContent && sigma == this.sigma && colorFilter === this.colorFilter) return

        isEffectOfOldContent = false
        this.sigma = sigma
        this.colorFilter = colorFilter
        node.setRenderEffect(renderEffectOf(platformRadiusForSigma(sigma), colorFilter))
    }

    fun draw(canvas: Canvas, area: Rect, clip: Path?, originInHost: IntOffset, alpha: Int) {
        node.setAlpha(alpha / OPAQUE.toFloat())
        canvas.withClip(area) {
            if (clip != null) clipPath(clip)
            translate(-originInHost.x.toFloat(), -originInHost.y.toFloat())
            scale(HOST_PIXELS_PER_NODE_PIXEL, HOST_PIXELS_PER_NODE_PIXEL)
            drawRenderNode(node)
        }
    }

    fun discard() = node.discardDisplayList()
}

@RequiresApi(Build.VERSION_CODES.S)
private fun renderEffectOf(radiusPx: Float, colorFilter: ColorFilter?): RenderEffect? {
    val blur = if (radiusPx > 0f) RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP) else null

    return when {
        colorFilter == null -> blur
        blur == null -> RenderEffect.createColorFilterEffect(colorFilter)
        else -> RenderEffect.createColorFilterEffect(colorFilter, blur)
    }
}
