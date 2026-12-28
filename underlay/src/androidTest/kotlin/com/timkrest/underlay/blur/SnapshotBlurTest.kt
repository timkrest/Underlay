// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Picture
import android.graphics.Rect
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.timkrest.underlay.halves
import com.timkrest.underlay.pixelAt
import com.timkrest.underlay.snapshot.CaptureScale
import com.timkrest.underlay.snapshot.HostColors
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.SnapshotBlur
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class SnapshotBlurTest {

    @Test
    fun theCpuBlendsTheSeamBetweenTwoHalves() {
        val seam = BoxBlurOnCpu().imageOf(halves(), SIGMA).onSoftwareCanvas().pixelAt(SEAM_PX, CENTER_PX)

        assertTrue(seam.isMixed(), "the seam was not mixed: $seam")
    }

    @Test
    fun theWeakestRadiusAlreadySoftensTheSeamOnTheCpu() {
        val capture = halves()
        val sharp = BoxBlurOnCpu().imageOf(capture, sigma = 0f).onSoftwareCanvas().pixelAt(AROUND_THE_SEAM_PX, CENTER_PX)
        val soft = BoxBlurOnCpu().imageOf(capture, WEAKEST_SIGMA).onSoftwareCanvas().pixelAt(AROUND_THE_SEAM_PX, CENTER_PX)

        assertTrue(soft.red - sharp.red > NOTICEABLE, "the seam stayed sharp: $sharp, then $soft")
    }

    @Test
    fun aStrongBlurOnTheCpuStaysCentredOnTheSeam() {
        val blurred = BoxBlurOnCpu().imageOf(halves(), SIGMA).onSoftwareCanvas()

        for (distance in 1..16 * CaptureScale.DOWNSCALE) {
            val before = blurred.pixelAt(SEAM_PX - distance, CENTER_PX)
            val after = blurred.pixelAt(SEAM_PX + distance - 1, CENTER_PX)
            assertEquals(before.red, after.blue, absoluteTolerance = 0.02f, "$distance px from the seam")
        }
    }

    @Test
    fun aStrongBlurOnTheCpuCoversAnOddCaptureToItsEdge() {
        val blurred = BoxBlurOnCpu().imageOf(halves(CAPTURE_PX - 1), SIGMA).onSoftwareCanvas()
        val lastPx = (CAPTURE_PX - 1) * CaptureScale.DOWNSCALE - 1

        assertEquals(Color.Blue, blurred.pixelAt(lastPx, lastPx))
    }

    @Test
    fun aTranslucentCaptureKeepsItsColorOnTheCpu() {
        val capture = createBitmap(CAPTURE_PX, CAPTURE_PX).apply { eraseColor(argb(10, 100, 0, 200)) }.asImageBitmap()
        val sharp = BoxBlurOnCpu().imageOf(capture, sigma = 0f).onSoftwareCanvas().pixelAt(CENTER_PX, CENTER_PX)

        for (sigma in listOf(WEAKEST_SIGMA, WEAKER_SIGMA, SIGMA)) {
            assertEquals(sharp, BoxBlurOnCpu().imageOf(capture, sigma).onSoftwareCanvas().pixelAt(CENTER_PX, CENTER_PX))
        }
    }

    @Test
    fun theGpuBlendsTheSeamBetweenTwoHalves() {
        val seam = blurOnGpu().imageOf(halves(), SIGMA).onHardwareCanvas().pixelAt(SEAM_PX, CENTER_PX)

        assertTrue(seam.isMixed(), "the seam was not mixed: $seam")
    }

    @Test
    fun aStrongBlurOnTheGpuStaysCentredOnTheSeam() {
        for (sigma in listOf(SIGMA, STRONGER_SIGMA)) {
            val blurred = blurOnGpu().imageOf(halves(), sigma).onHardwareCanvas()

            for (distance in 1..16 * CaptureScale.DOWNSCALE) {
                val before = blurred.pixelAt(SEAM_PX - distance, CENTER_PX)
                val after = blurred.pixelAt(SEAM_PX + distance - 1, CENTER_PX)
                assertEquals(before.red, after.blue, absoluteTolerance = 0.02f, "$distance px from the seam at sigma $sigma")
            }
        }
    }

    @Test
    fun aStrongBlurOnTheGpuCoversAnOddCaptureToItsEdge() {
        for (size in listOf(CAPTURE_PX - 1, CAPTURE_PX - 3)) {
            for (sigma in listOf(SIGMA, STRONGER_SIGMA)) {
                val last = blurOnGpu().imageOf(filledWith(Color.Green, size), sigma).onHardwareCanvas()
                    .pixelAt(size * CaptureScale.DOWNSCALE - 1, size * CaptureScale.DOWNSCALE - 1)

                assertEquals(Color.Green, last, "the last pixel of $size at sigma $sigma")
            }
        }
    }

    @Test
    fun theStepToHalvedPixelsHardlyShowsOnTheGpu() {
        val before = blurOnGpu().imageOf(halves(), HALVING_FROM_SIGMA - 0.01f).onHardwareCanvas()
        val after = blurOnGpu().imageOf(halves(), HALVING_FROM_SIGMA + 0.01f).onHardwareCanvas()

        for (x in 0 until VIEW_PX) {
            assertEquals(before.pixelAt(x, CENTER_PX).red, after.pixelAt(x, CENTER_PX).red, absoluteTolerance = 0.02f, "at $x px")
        }
    }

    @Test
    fun aSoftwareCanvasGetsTheGpuSnapshotBlurred() {
        val seam = blurOnGpu().imageOf(halves(), SIGMA).onSoftwareCanvas().pixelAt(SEAM_PX, CENTER_PX)

        assertTrue(seam.isMixed(), "the seam was not mixed: $seam")
    }

    @Test
    fun withoutARadiusTheCpuKeepsTheCaptureSharp() {
        val besideTheSeam = BoxBlurOnCpu().imageOf(halves(), sigma = 0f).onSoftwareCanvas().pixelAt(BESIDE_THE_SEAM_PX, CENTER_PX)

        assertEquals(Color.Blue, besideTheSeam)
    }

    @Test
    fun withoutARadiusTheGpuKeepsTheCaptureSharp() {
        val besideTheSeam = blurOnGpu().imageOf(halves(), sigma = 0f).onHardwareCanvas().pixelAt(BESIDE_THE_SEAM_PX, CENTER_PX)

        assertEquals(Color.Blue, besideTheSeam)
    }

    @Test
    fun aNewRadiusReblursTheSameCaptureOnTheGpu() {
        val blur = blurOnGpu()
        val capture = halves()

        val sharp = blur.imageOf(capture, WEAKER_SIGMA).onHardwareCanvas().pixelAt(BESIDE_THE_SEAM_PX, CENTER_PX)
        val soft = blur.imageOf(capture, SIGMA).onHardwareCanvas().pixelAt(BESIDE_THE_SEAM_PX, CENTER_PX)

        assertTrue(soft.red - sharp.red > NOTICEABLE, "a wider blur brought no more red over: $sharp, then $soft")
    }

    @Test
    fun aNewCaptureReplacesTheOneOnTheGpu() {
        val blur = blurOnGpu()
        blur.imageOf(halves(), SIGMA).onHardwareCanvas()

        val shown = blur.imageOf(filledWith(Color.Green), SIGMA).onHardwareCanvas().pixelAt(CENTER_PX, CENTER_PX)

        assertEquals(Color.Green, shown)
    }

    @Test
    fun aClearedCacheDrawsAgainOnTheGpu() {
        val blur = blurOnGpu()
        val image = blur.imageOf(filledWith(Color.Green), SIGMA)
        image.onHardwareCanvas()

        blur.clearCache()

        assertEquals(Color.Green, image.onHardwareCanvas().pixelAt(CENTER_PX, CENTER_PX))
    }

    private fun blurOnGpu(): SnapshotBlur {
        assumeTrue("RenderEffect arrives in API 31", Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        return BlurOnGpu()
    }

    private fun SnapshotBlur.imageOf(capture: ImageBitmap, sigma: Float): HostImage = runBlocking { blur(capture, sigma) }

    private fun HostImage.onSoftwareCanvas(): ImageBitmap =
        createBitmap(VIEW_PX, VIEW_PX).also { drawOver(Canvas(it)) }.asImageBitmap()

    private fun HostImage.onHardwareCanvas(): ImageBitmap = Bitmap.createBitmap(DrawnOnTheGpu { drawOver(it) }).asImageBitmap()

    private fun HostImage.drawOver(canvas: Canvas) =
        draw(canvas, Rect(0, 0, VIEW_PX, VIEW_PX), HostColors(), OPAQUE)

    private fun filledWith(color: Color, size: Int = CAPTURE_PX): ImageBitmap =
        createBitmap(size, size).also { Canvas(it).drawRGB(0, (color.green * OPAQUE).toInt(), 0) }.asImageBitmap()

    private fun Color.isMixed(): Boolean = red in MIXED && blue in MIXED

    private class DrawnOnTheGpu(private val drawContent: (Canvas) -> Unit) : Picture() {

        override fun getWidth(): Int = VIEW_PX

        override fun getHeight(): Int = VIEW_PX

        override fun requiresHardwareAcceleration(): Boolean = true

        override fun draw(canvas: Canvas) = drawContent(canvas)
    }

    private companion object {
        const val SIGMA = 8f
        const val STRONGER_SIGMA = 12f
        const val WEAKER_SIGMA = 2f
        const val WEAKEST_SIGMA = 0.56f
        const val CAPTURE_PX = 64
        const val NOTICEABLE = 0.1f
        const val VIEW_PX = CAPTURE_PX * CaptureScale.DOWNSCALE
        val CENTER_PX = VIEW_PX / 2
        val SEAM_PX = VIEW_PX / 2
        val AROUND_THE_SEAM_PX = SEAM_PX + 2
        val BESIDE_THE_SEAM_PX = SEAM_PX + 3 * CaptureScale.DOWNSCALE
        val MIXED = 0.15f..0.85f
    }
}
