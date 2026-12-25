// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
class ScaledOverlayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private var scale by mutableFloatStateOf(HALF)
    private var rotation by mutableFloatStateOf(0f)
    private val besideTheBorder get() = with(compose.density) { BESIDE_THE_BORDER.toPx() }

    @Test
    fun aSnapshotUnderAScaledOverlayLinesUpWithTheHost() {
        showComposeOverlay(liveSnapshot = false)

        assertTheBackdropLinesUpWithTheHost()
    }

    @Test
    fun aLiveSnapshotUnderAScaledOverlayLinesUpWithTheHost() {
        showComposeOverlay(liveSnapshot = true)

        assertTheBackdropLinesUpWithTheHost()
    }

    @Test
    fun theBackdropStaysPutWhileTheOverlayGrows() {
        showComposeOverlay(liveSnapshot = false)

        listOf(0.7f, 0.9f, 1f).forEach { grown ->
            scale = grown

            assertTheBackdropLinesUpWithTheHost()
        }
    }

    @Test
    fun aSnapshotUnderARotatedOverlayLinesUpWithTheHost() {
        rotation = QUARTER_TURN
        showComposeOverlay(liveSnapshot = false)

        assertTheBackdropLinesUpWithTheHost()
    }

    @Test
    fun aSnapshotUnderAScaledViewLinesUpWithTheHost() {
        systemBlur.switchOff()
        compose.setContent { HalvedHost() }
        val dialog = compose.runOnUiThread {
            val overlay = View(compose.activity).apply {
                scaleX = HALF
                scaleY = HALF
                blurredUnderlay(with(compose.density) { BLUR.toPx() }, TINT.toArgb(), Color.Yellow.toArgb()) { reported += it }
            }
            Dialog(compose.activity).apply {
                setContentView(overlay)
                checkNotNull(window).run {
                    setDimAmount(0f)
                    setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                    setLayout(MATCH_PARENT, MATCH_PARENT)
                }
                show()
            }
        }

        assertTheBackdropLinesUpWithTheHost()

        compose.runOnUiThread { dialog.dismiss() }
    }

    @Test
    fun aCutoutUnderAScaledOverlayLinesUpWithItsTarget() {
        assumeTrue("Android 7.0 does not scale a path clip with its view", Build.VERSION.SDK_INT != Build.VERSION_CODES.N)
        val cutout = UnderlayCutout()
        showComposeOverlay(liveSnapshot = false, cutout) {
            Box(Modifier.size(TARGET_SIZE).underlayCutout(cutout).background(TARGET))
        }
        val halfOfTheTarget = with(compose.density) { TARGET_SIZE.toPx() / 2 }

        assertShows("the middle of the target", Offset.Zero, TARGET)
        assertShows("the edge inside the target", Offset(halfOfTheTarget - EDGE_PX, 0f), TARGET)
        assertShows("the host above it", Offset(besideTheBorder, -halfOfTheTarget * 1.6f), RIGHT.tinted(TINT))
    }

    @Test
    fun aShapeUnderAScaledOverlayIsScaledWithIt() {
        showComposeOverlay(liveSnapshot = false, shape = TOP_HALF)

        assertShows("the underlay in the upper half", Offset(besideTheBorder, -besideTheBorder), RIGHT.tinted(TINT))
        assertShows("the host above the underlay", Offset(besideTheBorder, -aboveTheHalvedOverlay()), RIGHT)
        assertShows("the host in the lower half", Offset(besideTheBorder, besideTheBorder), RIGHT)
    }

    @Test
    fun aLiveSnapshotLinesUpWithAScaledHostWindow() {
        val centerOfTheHost = narrowTheHostWindow()
        scale = 1f
        showComposeOverlay(liveSnapshot = true)

        assertTheBackdropLinesUpWithTheHost(centerOfTheHost)
    }

    private fun aboveTheHalvedOverlay(): Float =
        compose.runOnUiThread { compose.activity.findViewById<View>(android.R.id.content).height * 0.3f }

    private fun narrowTheHostWindow(): Offset = compose.runOnUiThread {
        val decorView = compose.activity.window.decorView
        decorView.pivotX = 0f
        decorView.scaleX = HALF
        Offset(-decorView.width * HALF / 2, 0f)
    }

    private fun showComposeOverlay(
        liveSnapshot: Boolean,
        cutout: UnderlayCutout? = null,
        shape: Shape? = null,
        target: @Composable () -> Unit = {},
    ) {
        systemBlur.switchOff()
        compose.setContent {
            HalvedHost(target)
            Dialog(onDismissRequest = {}, properties = FULL_WINDOW) {
                DropTheWindowDim()
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            rotationZ = rotation
                        }
                        .blurredUnderlay(
                            blurRadius = BLUR,
                            tint = TINT,
                            fallback = Color.Yellow,
                            liveSnapshot = liveSnapshot,
                            shape = shape,
                            cutout = cutout,
                            onSourceChange = { reported += it },
                        ),
                )
            }
        }
    }

    @Composable
    private fun HalvedHost(target: @Composable () -> Unit = {}) = Box(Modifier.fillMaxSize(), Alignment.Center) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().background(LEFT))
            Box(Modifier.weight(1f).fillMaxHeight().background(RIGHT))
        }
        target()
    }

    private fun assertTheBackdropLinesUpWithTheHost(centerOfTheHost: Offset = Offset.Zero) {
        compose.awaitOrFail({ "no snapshot, reported $reported" }) { reported.lastOrNull() == UnderlaySource.Snapshot }
        compose.waitForIdle()
        SystemClock.sleep(SETTLE_MILLIS)

        assertShows("the left of the border", centerOfTheHost - Offset(besideTheBorder, 0f), LEFT.tinted(TINT))
        assertShows("the right of the border", centerOfTheHost + Offset(besideTheBorder, 0f), RIGHT.tinted(TINT))
    }

    private fun assertShows(name: String, fromTheCenter: Offset, expected: Color) {
        val center = compose.runOnUiThread { compose.activity.findViewById<View>(android.R.id.content).centerOnScreen() }
        var shown: Color? = null
        compose.awaitOrFail({ "expected $expected at $name, scale $scale, rotation $rotation, it shows $shown, reported $reported" }) {
            shown = screenshot().colorAt(center + fromTheCenter)
            shown?.matches(expected) == true
        }
    }

    private companion object {
        val LEFT = Color.Red
        val RIGHT = Color.Blue
        val TARGET = Color.White
        val TARGET_SIZE = 80.dp
        val BLUR = 8.dp
        val BESIDE_THE_BORDER = 30.dp
        val TOP_HALF: Shape = GenericShape { size, _ ->
            addRect(Rect(0f, 0f, size.width, size.height / 2))
        }
        val FULL_WINDOW = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        const val HALF = 0.5f
        const val QUARTER_TURN = 90f
        const val EDGE_PX = 3f
        const val SETTLE_MILLIS = 500L
    }
}
