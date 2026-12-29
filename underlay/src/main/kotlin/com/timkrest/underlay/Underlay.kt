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
    border: UnderlayBorder? = null,
    progress: (() -> Float)? = null,
    cutout: UnderlayCutout? = null,
    onLuminanceChange: ((Float) -> Unit)? = null,
    onSourceChange: ((UnderlaySource) -> Unit)? = null,
): Modifier = this then
    UnderlayElement(
        blurRadius = blurRadius,
        liveSnapshot = liveSnapshot,
        style = UnderlayStyle(
            tint = tint,
            fallback = fallback,
            shape = shape,
            noise = requireFraction("noise", noise),
            saturation = requireNotNegative("saturation", saturation),
            edge = edge,
            border = border,
            cutout = cutout,
        ),
        progress = progress,
        state = state,
        onLuminanceChange = onLuminanceChange,
        onSourceChange = onSourceChange,
    )

internal data class UnderlayStyle(
    val tint: Color,
    val fallback: Color,
    val shape: Shape?,
    val noise: Float,
    val saturation: Float,
    val edge: UnderlayEdge?,
    val border: UnderlayBorder?,
    val cutout: UnderlayCutout?,
) {

    fun lookAt(progress: UnderlayProgress, density: Density): UnderlayLook = UnderlayLook(
        tint = tint.toArgb(),
        fallback = fallback.toArgb(),
        noise = noise,
        saturation = saturation,
        edge = edge?.lookIn(density),
        border = border?.lookIn(density),
        progress = progress,
    )
}

internal data class UnderlayElement(
    val blurRadius: Dp,
    val liveSnapshot: Boolean,
    val style: UnderlayStyle,
    val progress: (() -> Float)?,
    val state: UnderlayState?,
    val onLuminanceChange: ((Float) -> Unit)?,
    val onSourceChange: ((UnderlaySource) -> Unit)?,
) : ModifierNodeElement<UnderlayNode>() {

    val isMeasured: Boolean get() = onLuminanceChange != null

    val refreshes: Int get() = state?.refreshes ?: 0

    override fun create(): UnderlayNode = UnderlayNode(this)

    override fun update(node: UnderlayNode) = node.update(this)

    override fun InspectorInfo.inspectableProperties() {
        name = "blurredUnderlay"
        properties["blurRadius"] = blurRadius
        properties["tint"] = style.tint
        properties["fallback"] = style.fallback
        properties["liveSnapshot"] = liveSnapshot
        properties["state"] = state
        properties["shape"] = style.shape
        properties["noise"] = style.noise
        properties["saturation"] = style.saturation
        properties["edge"] = style.edge
        properties["border"] = style.border
        properties["progress"] = progress
        properties["cutout"] = style.cutout
    }
}
