// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CutoutPlacementTest {

    @Test
    fun `a target in full view is visible over its whole bounds`() {
        val placement = placement(visibleArea = SCREEN)

        assertEquals(TARGET, placement?.bounds)
        assertEquals(TARGET, placement?.visible)
    }

    @Test
    fun `a half clipped target keeps its bounds and shows the rest`() {
        val placement = placement(visibleArea = SCREEN.copy(top = 250f))

        assertEquals(TARGET, placement?.bounds)
        assertEquals(TARGET.copy(top = 250f), placement?.visible)
    }

    @Test
    fun `a target clipped away has no placement`() {
        assertNull(placement(visibleArea = SCREEN.copy(top = TARGET.bottom)))
        assertNull(placement(visibleArea = Rect.Zero))
    }

    @Test
    fun `an empty target has no placement`() {
        assertNull(placement(visibleArea = SCREEN, bounds = TARGET.copy(right = TARGET.left)))
    }

    @Test
    fun `a placement is translated into the overlay`() {
        val placement = assertNotNull(placement(visibleArea = SCREEN.copy(top = 250f))).relativeTo(Offset(40f, 60f))

        assertEquals(Rect(60f, 140f, 260f, 240f), placement.bounds)
        assertEquals(Rect(60f, 190f, 260f, 240f), placement.visible)
    }

    @Test
    fun `a target and an overlay moving together keep the placement`() {
        val step = Offset(0f, 30f)
        val before = placement(visibleArea = SCREEN)?.relativeTo(Offset.Zero)
        val target = TARGET.translate(step)

        assertEquals(before, placement(visibleArea = SCREEN, bounds = target)?.relativeTo(step))
        assertNotEquals(before, placement(visibleArea = SCREEN, bounds = target)?.relativeTo(Offset.Zero))
    }

    private fun placement(visibleArea: Rect, bounds: Rect = TARGET): CutoutPlacement? =
        CutoutPlacement.orNull(RectangleShape, bounds, visibleArea, Density(2f), LayoutDirection.Ltr)

    private companion object {
        val SCREEN = Rect(0f, 0f, 1000f, 2000f)
        val TARGET = Rect(100f, 200f, 300f, 300f)
    }
}
