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
import androidx.core.graphics.withSave
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import com.timkrest.underlay.snapshot.CaptureScale
import com.timkrest.underlay.snapshot.HostColors
import com.timkrest.underlay.snapshot.HostEffect

@RequiresApi(Build.VERSION_CODES.S)
internal class BlurredNode(private val name: String) {

    private data class Recorded(val content: Any, val region: Rect, val halvings: Int)

    private val pyramid = mutableListOf(RenderNode(name))
    private var recorded: Recorded? = null
    private var effectOnTop: HostEffect? = null

    fun draw(
        canvas: Canvas,
        content: Any,
        region: Rect,
        effect: HostEffect,
        alpha: Int,
        drawContent: RecordingCanvas.() -> Unit,
    ) {
        val blur = HalvedSigma.of(effect.sigma)
        val top = recordIfNew(Recorded(content, region.startingOnMultipleOf(1 shl blur.halvings), blur.halvings), drawContent)
        val isBlurred = effect.sigma > 0f
        if (effect != effectOnTop) {
            effectOnTop = effect
            top.setRenderEffect(renderEffect(blur.sigma, effect.colors))
            top.setUseCompositingLayer(isBlurred, null)
        }

        canvas.withHalvedPixels(blur.halvings) {
            if (isBlurred) drawAtHostScale(top, alpha) else drawSharp(top, alpha)
        }
    }

    fun discard() {
        pyramid.forEach(RenderNode::discardDisplayList)
        recorded = null
    }

    private fun recordIfNew(wanted: Recorded, drawContent: RecordingCanvas.() -> Unit): RenderNode {
        while (pyramid.size <= wanted.halvings) pyramid += RenderNode("$name/${2 shl pyramid.lastIndex}")
        val levels = pyramid.subList(0, wanted.halvings + 1)
        if (wanted == recorded && levels.all(RenderNode::hasDisplayList)) return levels.last()

        recorded = wanted
        effectOnTop = null
        levels.first().record(wanted.region, drawContent)
        levels.zipWithNext { finer, coarser ->
            finer.keepAsPixels()
            coarser.recordHalved(finer)
        }
        return levels.last()
    }
}

@RequiresApi(Build.VERSION_CODES.S)
internal fun Canvas.drawAtHostScale(node: RenderNode, alpha: Int) {
    node.setAlpha(alpha / OPAQUE.toFloat())
    withScale(CaptureScale.DOWNSCALE.toFloat(), CaptureScale.DOWNSCALE.toFloat()) { drawRenderNode(node) }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun Canvas.drawSharp(node: RenderNode, alpha: Int) = withSave {
    if (alpha < OPAQUE) saveLayerAlpha(null, alpha)
    drawAtHostScale(node, OPAQUE)
}

private inline fun Canvas.withHalvedPixels(halvings: Int, draw: Canvas.() -> Unit) {
    val hostPixels = (1 shl halvings).toFloat()
    withScale(hostPixels, hostPixels, block = draw)
}

private fun Rect.startingOnMultipleOf(step: Int): Rect = Rect(left.floorDiv(step) * step, top.floorDiv(step) * step, right, bottom)

@RequiresApi(Build.VERSION_CODES.S)
private fun RenderNode.record(region: Rect, drawContent: RecordingCanvas.() -> Unit) {
    setPosition(region)
    val recording = beginRecording()
    recording.translate(-region.left.toFloat(), -region.top.toFloat())
    recording.drawContent()
    endRecording()
}

@RequiresApi(Build.VERSION_CODES.S)
private fun RenderNode.keepAsPixels() {
    setRenderEffect(null)
    setUseCompositingLayer(true, null)
    setAlpha(1f)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun RenderNode.recordHalved(finer: RenderNode) {
    val missingColumn = finer.right % 2
    val missingRow = finer.bottom % 2
    val halved = Rect(finer.left / 2, finer.top / 2, (finer.right + missingColumn) / 2, (finer.bottom + missingRow) / 2)
    record(halved) {
        scale(0.5f, 0.5f)
        for (down in missingRow downTo 0) {
            for (right in missingColumn downTo 0) {
                withTranslation(right.toFloat(), down.toFloat()) { drawRenderNode(finer) }
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun renderEffect(sigma: Float, colors: HostColors): RenderEffect? {
    val radiusPx = platformRadiusForSigma(sigma)
    val blur = if (radiusPx > 0f) RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP) else null

    return colors.filtersInOrder().fold(blur) { input, filter ->
        if (input == null) RenderEffect.createColorFilterEffect(filter) else RenderEffect.createColorFilterEffect(filter, input)
    }
}
