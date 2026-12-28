// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.timkrest.underlay.snapshot.requireSaturation

public fun Modifier.blurredUnderlay(
    blurRadius: Dp,
    tint: Color,
    fallback: Color,
    liveSnapshot: Boolean = false,
    state: UnderlayState? = null,
    shape: Shape? = null,
    noise: Float = 0f,
    saturation: Float = 1f,
    edge: UnderlayEdge? = null,
    progress: (() -> Float)? = null,
    cutout: UnderlayCutout? = null,
    onLuminanceChange: ((Float) -> Unit)? = null,
    onSourceChange: ((UnderlaySource) -> Unit)? = null,
): Modifier = this then
    UnderlayElement(
        blurRadius = blurRadius,
        tint = tint,
        fallback = fallback,
        liveSnapshot = liveSnapshot,
        state = state,
        shape = shape,
        noise = requireNoise(noise),
        saturation = requireSaturation(saturation),
        edge = edge,
        progress = progress,
        cutout = cutout,
        onLuminanceChange = onLuminanceChange,
        onSourceChange = onSourceChange,
    )

internal data class UnderlayElement(
    val blurRadius: Dp,
    val tint: Color,
    val fallback: Color,
    val liveSnapshot: Boolean,
    val state: UnderlayState?,
    val shape: Shape?,
    val noise: Float,
    val saturation: Float,
    val edge: UnderlayEdge?,
    val progress: (() -> Float)?,
    val cutout: UnderlayCutout?,
    val onLuminanceChange: ((Float) -> Unit)?,
    val onSourceChange: ((UnderlaySource) -> Unit)?,
) : ModifierNodeElement<UnderlayNode>() {

    val isMeasured: Boolean get() = onLuminanceChange != null

    val refreshes: Int get() = state?.refreshes ?: 0

    override fun create(): UnderlayNode = UnderlayNode(this)

    override fun update(node: UnderlayNode) = node.update(this)

    fun lookAt(progress: UnderlayProgress, density: Density): UnderlayLook = UnderlayLook(
        tint = tint.toArgb(),
        fallback = fallback.toArgb(),
        noise = noise,
        saturation = saturation,
        edge = edge?.lookIn(density),
        progress = progress,
    )

    fun paintsLike(other: UnderlayElement): Boolean =
        tint == other.tint &&
            fallback == other.fallback &&
            shape == other.shape &&
            noise == other.noise &&
            saturation == other.saturation &&
            edge == other.edge &&
            cutout === other.cutout

    override fun InspectorInfo.inspectableProperties() {
        name = "blurredUnderlay"
        properties["blurRadius"] = blurRadius
        properties["tint"] = tint
        properties["fallback"] = fallback
        properties["liveSnapshot"] = liveSnapshot
        properties["state"] = state
        properties["shape"] = shape
        properties["noise"] = noise
        properties["saturation"] = saturation
        properties["edge"] = edge
        properties["progress"] = progress
        properties["cutout"] = cutout
    }
}
