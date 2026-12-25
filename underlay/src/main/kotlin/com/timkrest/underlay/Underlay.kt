// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp

public fun Modifier.blurredUnderlay(
    blurRadius: Dp,
    tint: Color,
    fallback: Color,
    liveSnapshot: Boolean = false,
    state: UnderlayState? = null,
    shape: Shape? = null,
    noise: Float = 0f,
    progress: (() -> Float)? = null,
    cutout: UnderlayCutout? = null,
    onSourceChange: ((UnderlaySource) -> Unit)? = null,
): Modifier = this then
    UnderlayElement(blurRadius, tint, fallback, liveSnapshot, state, shape, requireNoise(noise), progress, cutout, onSourceChange)

internal data class UnderlayElement(
    val blurRadius: Dp,
    val tint: Color,
    val fallback: Color,
    val liveSnapshot: Boolean,
    val state: UnderlayState?,
    val shape: Shape?,
    val noise: Float,
    val progress: (() -> Float)?,
    val cutout: UnderlayCutout?,
    val onSourceChange: ((UnderlaySource) -> Unit)?,
) : ModifierNodeElement<UnderlayNode>() {

    val refreshes: Int get() = state?.refreshes ?: 0

    override fun create(): UnderlayNode = UnderlayNode(this)

    override fun update(node: UnderlayNode) = node.update(this)

    fun paintsLike(other: UnderlayElement): Boolean =
        tint == other.tint &&
            fallback == other.fallback &&
            shape == other.shape &&
            noise == other.noise &&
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
        properties["progress"] = progress
        properties["cutout"] = cutout
    }
}
