// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.backdrop

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Test
import kotlin.test.assertEquals

class BlurAreaTest {

    @Test
    fun `a filling round rect blurs under the window`() {
        val area = BlurArea.underShape(CORNER_PX, IntRect(IntOffset.Zero, WINDOW), WINDOW)

        assertEquals(BlurArea.UnderWindow(CORNER_PX), area)
    }

    @Test
    fun `a shape smaller than the window gets no system blur`() {
        val area = BlurArea.underShape(CORNER_PX, IntRect(IntOffset.Zero, IntSize(WINDOW.width, WINDOW.height - 1)), WINDOW)

        assertEquals(BlurArea.SnapshotOnly, area)
    }

    @Test
    fun `an offset shape gets no system blur`() {
        val area = BlurArea.underShape(CORNER_PX, IntRect(IntOffset(0, 1), WINDOW), WINDOW)

        assertEquals(BlurArea.SnapshotOnly, area)
    }

    @Test
    fun `an unsupported shape gets no system blur`() {
        val area = BlurArea.underShape(uniformCornerRadiusPx = null, IntRect(IntOffset.Zero, WINDOW), WINDOW)

        assertEquals(BlurArea.SnapshotOnly, area)
    }

    @Test
    fun `a window not laid out yet gets no system blur`() {
        val area = BlurArea.underShape(CORNER_PX, IntRect(IntOffset.Zero, IntSize.Zero), IntSize.Zero)

        assertEquals(BlurArea.SnapshotOnly, area)
    }

    private companion object {
        const val CORNER_PX = 24f
        val WINDOW = IntSize(320, 480)
    }
}
