// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class BitmapImageTest {

    private val snapshot = createBitmap(6, 1).apply {
        eraseColor(Color.BLUE)
        setPixel(2, 0, Color.RED)
        setPixel(3, 0, Color.RED)
    }

    @Test
    fun aHostPixelIsDrawnWhereTheHostHasIt() {
        val drawn = drawn()

        assertEquals(Color.RED, drawn.getPixel(RED_CENTER_PX, 1))
        assertEquals(Color.BLUE, drawn.getPixel(HOST_PX - 1, 1))
    }

    @Test
    fun outsideTheHostNothingIsDrawn() {
        assertEquals(Color.TRANSPARENT, drawn().getPixel(HOST_PX, 1))
    }

    @Test
    fun aSmallerCopyIsScaledToTheSameHost() {
        val drawn = drawn(hostPixelsPerPixel = 2 * CaptureScale.DOWNSCALE)

        assertEquals(Color.RED, drawn.getPixel(2 * RED_CENTER_PX, 1))
    }

    private fun drawn(hostPixelsPerPixel: Int = CaptureScale.DOWNSCALE): Bitmap =
        createBitmap(AREA.width(), AREA.height()).also {
            BitmapImage(snapshot, hostPixelsPerPixel).draw(Canvas(it), AREA, colorFilter = null, alpha = 255)
        }

    private companion object {
        val AREA = Rect(0, 0, 48, 4)
        const val RED_CENTER_PX = 12
        const val HOST_PX = 6 * CaptureScale.DOWNSCALE
    }
}
