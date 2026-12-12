// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CornerRadiusTest {

    @Test
    fun `a rectangle has square corners`() {
        assertEquals(0f, Outline.Rectangle(SIZE.toRect()).uniformCornerRadiusOver(SIZE))
    }

    @Test
    fun `equal round corners give their radius`() {
        val outline = Outline.Rounded(RoundRect(SIZE.toRect(), CornerRadius(RADIUS_PX)))

        assertEquals(RADIUS_PX, outline.uniformCornerRadiusOver(SIZE))
    }

    @Test
    fun `uneven corners have no single radius`() {
        val roundRect = RoundRect(
            rect = SIZE.toRect(),
            topLeft = CornerRadius(RADIUS_PX),
            topRight = CornerRadius(RADIUS_PX),
            bottomRight = CornerRadius.Zero,
            bottomLeft = CornerRadius.Zero,
        )

        assertNull(roundRect.uniformCornerRadiusOver(SIZE))
    }

    @Test
    fun `elliptical corners have no single radius`() {
        val roundRect = RoundRect(SIZE.toRect(), CornerRadius(RADIUS_PX, RADIUS_PX / 2))

        assertNull(roundRect.uniformCornerRadiusOver(SIZE))
    }

    @Test
    fun `a smaller outline has no radius`() {
        val inset = Rect(1f, 1f, SIZE.width - 1f, SIZE.height - 1f)

        assertNull(Outline.Rectangle(inset).uniformCornerRadiusOver(SIZE))
        assertNull(Outline.Rounded(RoundRect(inset, CornerRadius(RADIUS_PX))).uniformCornerRadiusOver(SIZE))
    }

    private companion object {
        const val RADIUS_PX = 24f
        val SIZE = Size(320f, 480f)
    }
}
