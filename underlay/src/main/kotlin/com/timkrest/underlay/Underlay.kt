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
    onSourceChange: ((UnderlaySource) -> Unit)? = null,
): Modifier = this then UnderlayElement(blurRadius, tint, fallback, liveSnapshot, state, shape, requireNoise(noise), onSourceChange)

@Deprecated("Kept for binary compatibility", level = DeprecationLevel.HIDDEN)
public fun Modifier.blurredUnderlay(
    blurRadius: Dp,
    tint: Color,
    fallback: Color,
    liveSnapshot: Boolean = false,
    state: UnderlayState? = null,
    onSourceChange: ((UnderlaySource) -> Unit)? = null,
): Modifier = blurredUnderlay(blurRadius, tint, fallback, liveSnapshot, state, shape = null, noise = 0f, onSourceChange)

private data class UnderlayElement(
    private val blurRadius: Dp,
    private val tint: Color,
    private val fallback: Color,
    private val liveSnapshot: Boolean,
    private val state: UnderlayState?,
    private val shape: Shape?,
    private val noise: Float,
    private val onSourceChange: ((UnderlaySource) -> Unit)?,
) : ModifierNodeElement<UnderlayNode>() {

    override fun create(): UnderlayNode =
        UnderlayNode(blurRadius, tint, fallback, liveSnapshot, state, shape, noise, onSourceChange)

    override fun update(node: UnderlayNode) {
        node.update(blurRadius, tint, fallback, liveSnapshot, state, shape, noise, onSourceChange)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "blurredUnderlay"
        properties["blurRadius"] = blurRadius
        properties["tint"] = tint
        properties["fallback"] = fallback
        properties["liveSnapshot"] = liveSnapshot
        properties["state"] = state
        properties["shape"] = shape
        properties["noise"] = noise
    }
}
