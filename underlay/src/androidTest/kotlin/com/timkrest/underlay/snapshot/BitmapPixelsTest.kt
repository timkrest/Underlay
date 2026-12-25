// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class BitmapPixelsTest {

    @Test
    fun averagingRepeatsTheEdgePastTheLastPixel() {
        val narrow = createBitmap(1, 1).apply { eraseColor(Color.RED) }

        val averaged = narrow.averagedInPairs(width = 2, height = 2)

        assertEquals(Color.RED, averaged.getPixel(0, 0))
        assertEquals(Color.RED, averaged.getPixel(1, 1))
    }
}
