// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.graphics.Bitmap
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.timkrest.underlay.matches
import com.timkrest.underlay.snapshot.CaptureScale
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class WindowCaptureTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var lineOffset by mutableIntStateOf(0)
    private var areLinesShown = false

    @Test
    fun theCaptureHasTheColorsOnScreen() {
        showFullScreen(Color.Red)

        val center = Color(captureHostWindow().centerPixel())

        assertTrue(center.matches(Color.Red), "captured $center")
        assertEquals(1f, center.alpha, "an opaque window must capture opaque")
    }

    @Test
    fun aCaptureReachesTheLastHostPixel() {
        showFullScreen(Color.Blue)
        val decorView = compose.activity.window.decorView

        val captured = captureHostWindow()

        assertEquals(CaptureScale.snapshotCeil(decorView.width), captured.width)
        assertEquals(CaptureScale.snapshotCeil(decorView.height), captured.height)
        assertEquals(1f, Color(captured.getPixel(captured.width - 1, captured.height - 1)).alpha, "the corner is empty")
    }

    @Test
    fun aThinLineWeighsTheSameWhereverItFalls() {
        assumeTrue("PixelCopy arrives in API 26", Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)

        val brightness = List(CaptureScale.DOWNSCALE) { offset ->
            showThinLines(offset)
            Color(captureHostWindow().centerPixel()).red
        }

        brightness.forEach { assertEquals(1f / CaptureScale.DOWNSCALE, it, absoluteTolerance = 0.02f, "of $brightness") }
    }

    private fun showThinLines(offset: Int) {
        lineOffset = offset
        if (!areLinesShown) {
            areLinesShown = true
            compose.setContent {
                Canvas(Modifier.fillMaxSize().background(Color.Black)) {
                    for (x in lineOffset until size.width.toInt() step CaptureScale.DOWNSCALE) {
                        drawRect(Color.White, Offset(x.toFloat(), 0f), Size(1f, size.height))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun showFullScreen(color: Color) {
        compose.setContent {
            Box(Modifier.fillMaxSize().background(color))
        }
        compose.waitForIdle()
    }

    private fun captureHostWindow(): Bitmap = runBlocking(AndroidUiDispatcher.Main) {
        awaitDrawnFrame()
        assertNotNull(compose.activity.window.captureDownscaled(), "the host window could not be captured")
    }

    private fun Bitmap.centerPixel(): Int = getPixel(width / 2, height / 2)
}
