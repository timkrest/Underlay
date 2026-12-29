// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.edge

import android.graphics.Canvas
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.withScale
import com.timkrest.underlay.blur.drawAtHostScale
import com.timkrest.underlay.snapshot.CaptureScale
import com.timkrest.underlay.window.isDrawnOnTheGpu

private const val HOST = "host"
private const val TO_SNAPSHOT = 1f / CaptureScale.DOWNSCALE

internal interface EdgeLens {

    fun draw(canvas: Canvas, edge: RoundedEdge, alpha: Int, drawHost: Canvas.(sigma: Float) -> Unit)
}

internal fun edgeLensOrNull(overlay: View): EdgeLens? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !overlay.isDrawnOnTheGpu()) return null

    return RuntimeShaderLens()
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class RuntimeShaderLens : EdgeLens {

    private val refractedHost = RenderNode("UnderlayRefractedHost")
    private val shader by lazy(LazyThreadSafetyMode.NONE) { RuntimeShader(EDGE_LENS_SHADER) }

    override fun draw(canvas: Canvas, edge: RoundedEdge, alpha: Int, drawHost: Canvas.(sigma: Float) -> Unit) {
        refractedHost.setPosition(0, 0, CaptureScale.snapshotCeil(edge.size.width), CaptureScale.snapshotCeil(edge.size.height))
        refractedHost.beginRecording().withScale(TO_SNAPSHOT, TO_SNAPSHOT) { drawHost(edge.look.blurRadius.snapshotSigma) }
        refractedHost.endRecording()
        refractedHost.setRenderEffect(refractionAlong(edge))
        canvas.drawAtHostScale(refractedHost, alpha)
    }

    private fun refractionAlong(edge: RoundedEdge): RenderEffect {
        val size = edge.size.toSize()
        val radii = edge.corners.fittedInto(size) * TO_SNAPSHOT
        val furthest = size.minDimension / 2 * TO_SNAPSHOT
        val refraction = (edge.look.refractionPx * TO_SNAPSHOT).coerceAtMost(furthest)
        val redRefraction = refraction * (1 - edge.look.dispersion)
        val blueRefraction = (refraction * (1 + edge.look.dispersion)).coerceAtMost(furthest)
        shader.setFloatUniform("size", size.width * TO_SNAPSHOT, size.height * TO_SNAPSHOT)
        shader.setFloatUniform("radii", radii.topLeft, radii.topRight, radii.bottomRight, radii.bottomLeft)
        shader.setFloatUniform("edgeWidth", (edge.look.widthPx * TO_SNAPSHOT).coerceAtMost(furthest))
        shader.setFloatUniform("refraction", redRefraction, refraction, blueRefraction)
        return RenderEffect.createRuntimeShaderEffect(shader, HOST)
    }
}
