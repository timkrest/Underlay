// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import android.graphics.Canvas
import android.graphics.RecordingCanvas
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.withScale
import com.timkrest.underlay.snapshot.CaptureScale
import com.timkrest.underlay.snapshot.HostColors

@RequiresApi(Build.VERSION_CODES.S)
internal class BlurredNode {

    private val node = RenderNode("UnderlayBlurredHost")
    private var sigma = 0f
    private var colors = HostColors()
    private var content: Any? = null
    private var isEffectOfOldContent = false

    fun recordIfNew(content: Any, region: Rect, drawContent: RecordingCanvas.() -> Unit) {
        if (content == this.content && isRecordedOver(region)) return

        this.content = content
        node.setPosition(region)

        val recording = node.beginRecording()
        recording.translate(-region.left.toFloat(), -region.top.toFloat())
        recording.drawContent()
        node.endRecording()
        isEffectOfOldContent = true
    }

    fun setEffect(sigma: Float, colors: HostColors) {
        if (!isEffectOfOldContent && sigma == this.sigma && colors == this.colors) return

        isEffectOfOldContent = false
        this.sigma = sigma
        this.colors = colors
        node.setRenderEffect(renderEffectOf(platformRadiusForSigma(sigma), colors))
    }

    fun draw(canvas: Canvas, alpha: Int) {
        node.setAlpha(alpha / OPAQUE.toFloat())
        canvas.withScale(CaptureScale.DOWNSCALE.toFloat(), CaptureScale.DOWNSCALE.toFloat()) { drawRenderNode(node) }
    }

    fun discard() {
        node.discardDisplayList()
        content = null
    }

    private fun isRecordedOver(region: Rect): Boolean = node.hasDisplayList() &&
        node.left == region.left &&
        node.top == region.top &&
        node.right == region.right &&
        node.bottom == region.bottom
}

@RequiresApi(Build.VERSION_CODES.S)
private fun renderEffectOf(radiusPx: Float, colors: HostColors): RenderEffect? {
    val blur = if (radiusPx > 0f) RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP) else null

    return colors.filtersInOrder().fold(blur) { input, filter ->
        if (input == null) RenderEffect.createColorFilterEffect(filter) else RenderEffect.createColorFilterEffect(filter, input)
    }
}
