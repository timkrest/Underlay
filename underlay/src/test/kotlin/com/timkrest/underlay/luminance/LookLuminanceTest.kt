// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.luminance

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.timkrest.underlay.UnderlayLook
import com.timkrest.underlay.UnderlaySource
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LookLuminanceTest {

    @Test
    fun `without a tint the host alone counts`() {
        val look = lookOf()

        assertLuminance(1f, look.luminanceOver(UnderlaySource.Snapshot, Color.White))
        assertLuminance(0f, look.luminanceOver(UnderlaySource.SystemBlur, Color.Black))
    }

    @Test
    fun `the tint covers the host by its alpha`() {
        val look = lookOf(tint = Color.Black.copy(alpha = 0.5f))

        assertLuminance(Color(0.5f, 0.5f, 0.5f).luminance(), look.luminanceOver(UnderlaySource.Snapshot, Color.White))
        assertLuminance(0f, lookOf(tint = Color.Black).luminanceOver(UnderlaySource.Snapshot, Color.White))
    }

    @Test
    fun `the grain pulls the host to gray`() {
        val gray = Color(0.5f, 0.5f, 0.5f).luminance()

        assertLuminance(gray, lookOf().copy(noise = 1f).luminanceOver(UnderlaySource.Snapshot, Color.White))
        assertLuminance(gray, lookOf().copy(noise = 1f).luminanceOver(UnderlaySource.Fallback, host = null))
    }

    @Test
    fun `saturation counts only where it is drawn`() {
        val gray = lookOf().copy(saturation = 0f)

        assertLuminance(Color(0.213f, 0.213f, 0.213f).luminance(), gray.luminanceOver(UnderlaySource.Snapshot, Color.Red))
        assertLuminance(Color.Red.luminance(), gray.luminanceOver(UnderlaySource.SystemBlur, Color.Red))
    }

    @Test
    fun `the fallback is measured without the host and the tint`() {
        val look = lookOf(tint = Color.Black, fallback = Color.White)

        assertLuminance(1f, look.luminanceOver(UnderlaySource.Fallback, Color.Black))
    }

    @Test
    fun `there is nothing to tell before the host is measured`() {
        assertNull(lookOf().luminanceOver(UnderlaySource.Snapshot, host = null))
        assertNull(lookOf().luminanceOver(UnderlaySource.Pending, Color.White))
    }

    private fun lookOf(tint: Color = Color.Transparent, fallback: Color = Color.Black) =
        UnderlayLook(tint.toArgb(), fallback.toArgb())

    private fun assertLuminance(expected: Float, actual: Float?) = assertEquals(expected, assertNotNull(actual), TOLERANCE)

    private companion object {
        const val TOLERANCE = 0.01f
    }
}
