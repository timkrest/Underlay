// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Matrix
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toIntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
class CutoutPlacementTest {

    @Test
    fun aTargetInFullViewIsVisibleOverItsWholeBounds() {
        val placement = assertNotNull(placement(visibleArea = SCREEN))

        assertEquals(TARGET, placement.bounds)
        assertEquals(TARGET, placement.visible)
    }

    @Test
    fun aHalfClippedTargetKeepsItsBoundsAndShowsTheRest() {
        val placement = assertNotNull(placement(visibleArea = SCREEN.copy(top = 250f)))

        assertEquals(TARGET, placement.bounds)
        assertEquals(TARGET.copy(top = 250f), placement.visible)
    }

    @Test
    fun aTargetClippedAwayHasNoPlacement() {
        assertNull(placement(visibleArea = SCREEN.copy(top = TARGET.bottom)))
        assertNull(placement(visibleArea = Rect.Zero))
    }

    @Test
    fun anEmptyTargetHasNoPlacement() {
        assertNull(placement(visibleArea = SCREEN, size = IntSize(0, TARGET.height.toInt())))
    }

    @Test
    fun aPlacementIsMappedIntoAScaledOverlay() {
        val screenToOverlay = Matrix().apply {
            setTranslate(-40f, -60f)
            postScale(2f, 2f)
        }

        val placement = assertNotNull(placement(visibleArea = SCREEN.copy(top = 250f))).mappedBy(screenToOverlay)

        assertEquals(Rect(120f, 280f, 520f, 480f), placement.bounds)
        assertEquals(Rect(120f, 380f, 520f, 480f), placement.visible)
    }

    @Test
    fun aTargetAndAnOverlayMovingTogetherKeepThePlacement() {
        val step = 30f
        val before = placement(visibleArea = SCREEN)
        val after = assertNotNull(placement(visibleArea = SCREEN, matrix = translation(TARGET.left, TARGET.top + step)))

        assertEquals(before, after.mappedBy(translation(0f, -step)))
        assertNotEquals(before, after)
    }

    private fun placement(
        visibleArea: Rect,
        size: IntSize = TARGET.size.toIntSize(),
        matrix: Matrix = translation(TARGET.left, TARGET.top),
    ): CutoutPlacement? =
        CutoutPlacement.orNull(RectangleShape, ShapeFrame(size, Density(2f), LayoutDirection.Ltr), matrix, visibleArea)

    private fun translation(x: Float, y: Float): Matrix = Matrix().apply { setTranslate(x, y) }

    private companion object {
        val SCREEN = Rect(0f, 0f, 1000f, 2000f)
        val TARGET = Rect(100f, 200f, 300f, 300f)
    }
}
