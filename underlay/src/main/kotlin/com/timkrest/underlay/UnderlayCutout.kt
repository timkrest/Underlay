// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo

@Stable
public class UnderlayCutout(public val shape: Shape = RectangleShape) {

    private val targets = mutableStateListOf<CutoutTarget>()

    internal fun add(target: CutoutTarget) {
        if (target !in targets) targets += target
    }

    internal fun remove(target: CutoutTarget): Boolean = targets.remove(target)

    internal fun placementOnScreen(): CutoutPlacement? = targets.lastOrNull()?.placementOnScreen(shape)
}

@Composable
public fun rememberUnderlayCutout(shape: Shape = RectangleShape): UnderlayCutout = remember(shape) { UnderlayCutout(shape) }

public fun Modifier.underlayCutout(cutout: UnderlayCutout): Modifier = this then UnderlayCutoutElement(cutout)

private data class UnderlayCutoutElement(val cutout: UnderlayCutout) : ModifierNodeElement<ComposeCutoutTarget>() {

    override fun create(): ComposeCutoutTarget = ComposeCutoutTarget(cutout)

    override fun update(node: ComposeCutoutTarget) = node.moveTo(cutout)

    override fun InspectorInfo.inspectableProperties() {
        name = "underlayCutout"
        properties["cutout"] = cutout
    }
}
