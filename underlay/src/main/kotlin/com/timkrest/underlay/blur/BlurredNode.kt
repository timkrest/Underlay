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
internal class BlurredNode(name: String) {

    private data class Effect(val sigma: Float, val colors: HostColors)

    private val node = RenderNode(name)
    private var content: Any? = null
    private var effectOfContent: Effect? = null

    fun recordIfNew(content: Any, region: Rect, drawContent: RecordingCanvas.() -> Unit) {
        if (content == this.content && isRecordedOver(region)) return

        this.content = content
        node.setPosition(region)

        val recording = node.beginRecording()
        recording.translate(-region.left.toFloat(), -region.top.toFloat())
        recording.drawContent()
        node.endRecording()
        effectOfContent = null
    }

    fun setEffect(sigma: Float, colors: HostColors) {
        val effect = Effect(sigma, colors)
        if (effect == effectOfContent) return

        effectOfContent = effect
        node.setRenderEffect(renderEffectOf(platformRadiusForSigma(sigma), colors))
    }

    fun draw(canvas: Canvas, alpha: Int) = canvas.drawAtHostScale(node, alpha)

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
internal fun Canvas.drawAtHostScale(node: RenderNode, alpha: Int) {
    node.setAlpha(alpha / OPAQUE.toFloat())
    withScale(CaptureScale.DOWNSCALE.toFloat(), CaptureScale.DOWNSCALE.toFloat()) { drawRenderNode(node) }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun renderEffectOf(radiusPx: Float, colors: HostColors): RenderEffect? {
    val blur = if (radiusPx > 0f) RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP) else null

    return colors.filtersInOrder().fold(blur) { input, filter ->
        if (input == null) RenderEffect.createColorFilterEffect(filter) else RenderEffect.createColorFilterEffect(filter, input)
    }
}
