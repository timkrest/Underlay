// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.edge

import android.graphics.Canvas
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.withScale
import com.timkrest.underlay.blur.OPAQUE
import com.timkrest.underlay.snapshot.CaptureScale

private const val HOST = "host"
private const val TO_SNAPSHOT = 1f / CaptureScale.DOWNSCALE

internal interface EdgeLens {

    fun draw(canvas: Canvas, size: IntSize, corners: CornerRadii, look: EdgeLook, alpha: Int, drawHost: Canvas.(sigma: Float) -> Unit)
}

internal fun edgeLensOrNull(): EdgeLens? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RuntimeShaderLens() else null

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class RuntimeShaderLens : EdgeLens {

    private val refractedHost = RenderNode("UnderlayRefractedHost")
    private val shader by lazy(LazyThreadSafetyMode.NONE) { RuntimeShader(EDGE_LENS_SHADER) }

    override fun draw(
        canvas: Canvas,
        size: IntSize,
        corners: CornerRadii,
        look: EdgeLook,
        alpha: Int,
        drawHost: Canvas.(sigma: Float) -> Unit,
    ) {
        refractedHost.setPosition(0, 0, CaptureScale.snapshotCeil(size.width), CaptureScale.snapshotCeil(size.height))
        refractedHost.beginRecording().withScale(TO_SNAPSHOT, TO_SNAPSHOT) { drawHost(look.blurRadius.snapshotSigma) }
        refractedHost.endRecording()
        refractedHost.setRenderEffect(refractionOf(size, corners, look))
        refractedHost.setAlpha(alpha / OPAQUE.toFloat())
        canvas.withScale(CaptureScale.DOWNSCALE.toFloat(), CaptureScale.DOWNSCALE.toFloat()) { drawRenderNode(refractedHost) }
    }

    private fun refractionOf(size: IntSize, corners: CornerRadii, look: EdgeLook): RenderEffect {
        val radii = corners.fittedInto(size.toSize()) * TO_SNAPSHOT
        val width = look.widthPx.coerceAtMost(minOf(size.width, size.height) / 2f)
        shader.setFloatUniform("size", size.width * TO_SNAPSHOT, size.height * TO_SNAPSHOT)
        shader.setFloatUniform("radii", radii.topLeft, radii.topRight, radii.bottomRight, radii.bottomLeft)
        shader.setFloatUniform("edgeWidth", width * TO_SNAPSHOT)
        shader.setFloatUniform("refraction", look.refractionPx * TO_SNAPSHOT)
        return RenderEffect.createRuntimeShaderEffect(shader, HOST)
    }
}
