// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.sqrt
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class EdgedUnderlayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private var edge by mutableStateOf<UnderlayEdge?>(null)
    private var bandWidth by mutableFloatStateOf(BAND_PX)
    private var scale by mutableFloatStateOf(1f)
    private var rotation by mutableFloatStateOf(0f)
    private var childShift by mutableFloatStateOf(Float.NaN)
    private var compositing by mutableStateOf(CompositingStrategy.Auto)
    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private var center: Offset? = null
    private var target: Offset? = null
    private lateinit var content: View
    private var dismiss: () -> Unit = {}

    @After
    fun closeTheOverlay() = compose.runOnUiThread { dismiss() }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun theHostRefractsAlongTheEdgeOfASnapshot() = assertRefractsAlongTheEdgeOnly(liveSnapshot = false)

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun theHostRefractsAlongTheEdgeOfALiveSnapshot() = assertRefractsAlongTheEdgeOnly(liveSnapshot = true)

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun theEdgeFollowsALiveHost() {
        edge = pixelEdge()
        showOverlay(liveSnapshot = true)
        assertShows("the edge", AT_THE_EDGE, INSIDE)

        bandWidth = EDGE_WIDTH_PX

        assertShows("the edge over a wider band", AT_THE_EDGE, BAND)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun theEdgeOfATurnedOverlayTurnsWithIt() {
        rotation = 45f
        bandWidth = OVERLAY_PX / 4f
        assertRefractsAlongTheEdgeOnly(liveSnapshot = false)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun theEdgeOfAScaledOverlayIsScaledWithIt() {
        scale = 0.5f
        bandWidth = BAND_PX * scale
        assertRefractsAlongTheEdgeOnly(liveSnapshot = false)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun theColorsPartAtTheEdgeOnly() {
        bandWidth = BAND_BETWEEN_RED_AND_GREEN_PX
        edge = pixelEdge(dispersion = 0.5f)
        showOverlay(liveSnapshot = false)

        assertShows("the edge", AT_THE_EDGE, RED_OF_THE_BAND_OVER_THE_INSIDE)
        assertShows("the left of the center", Offset(-BESIDE_THE_CENTER_PX, 0f), INSIDE)
        assertShows("the right of the center", Offset(BESIDE_THE_CENTER_PX, 0f), BEYOND_THE_CENTER)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun aRefractionStrongerThanTheOverlayIsWideStaysInsideIt() {
        edge = UnderlayEdge(EDGE_WIDTH_PX.toDp(), (OVERLAY_PX * 4f).toDp(), 0f.toDp(), dispersion = 0.5f)
        showOverlay(liveSnapshot = false)

        assertShows("the edge", AT_THE_EDGE, INSIDE)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun theEdgeOfASheetFollowsItsRoundTopCorners() {
        edge = pixelEdge()
        showOverlay(liveSnapshot = false, shape = RoundedCornerShape(topStart = CORNER_PX, topEnd = CORNER_PX))

        assertShows("the edge at the round corner", AT_THE_ROUND_CORNER, INSIDE)
        assertShows("the edge at the straight side", AT_THE_EDGE, INSIDE)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun theEdgeStaysWhereOnlyAPartOfItIsRepainted() {
        edge = pixelEdge()
        compositing = CompositingStrategy.Offscreen
        childShift = 0f
        showOverlay(liveSnapshot = false)
        assertShows("the child", AT_THE_EDGE, CHILD)

        childShift = CHILD_PX.toFloat()

        assertShows("the edge the child has left", AT_THE_EDGE, INSIDE)
        assertShows("the edge above the child", AT_THE_EDGE - Offset(0f, CHILD_PX * 2f), INSIDE)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun aCutoutStaysSharpAcrossTheEdge() {
        edge = pixelEdge()
        val cutout = UnderlayCutout()
        showOverlay(liveSnapshot = false, cutout = cutout)

        val inTheCutout = Offset(JUST_INSIDE_PX, 0f)
        assertShows("the edge above the cutout", inTheCutout - Offset(0f, CHILD_PX * 2f), INSIDE) { target }
        assertShows("the band in the cutout", inTheCutout, BAND) { target }
    }

    @Test
    @SdkSuppress(maxSdkVersion = Build.VERSION_CODES.S_V2)
    fun belowAndroid13TheEdgeIsLeftOut() {
        edge = pixelEdge()
        showOverlay(liveSnapshot = false)

        assertShows("the band under the edge", AT_THE_EDGE, BAND)
    }

    @Test
    fun anEdgeOnASoftwareLayerIsLeftOut() {
        systemBlur.switchOff()
        val underlay = showView(View.LAYER_TYPE_SOFTWARE)

        compose.runOnUiThread { underlay.setEdge(EDGE_WIDTH_PX, REFRACTION_PX, 0f) }

        assertShows("the band under the edge", AT_THE_EDGE, BAND)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun aViewTakesItsEdgeOnAndOff() {
        systemBlur.switchOff()
        val underlay = showView(View.LAYER_TYPE_NONE)
        assertShows("the band under no edge", AT_THE_EDGE, BAND)

        compose.runOnUiThread { underlay.setEdge(EDGE_WIDTH_PX, REFRACTION_PX, 0f) }
        assertShows("the edge", AT_THE_EDGE, INSIDE)

        compose.runOnUiThread { underlay.removeEdge() }
        assertShows("the band under a removed edge", AT_THE_EDGE, BAND)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun anEdgeOfAViewAttachedOnASoftwareLayerLeavesTheSystemBlurAlone() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
        val underlay = showView(View.LAYER_TYPE_SOFTWARE)
        compose.runOnUiThread { underlay.setEdge(EDGE_WIDTH_PX, REFRACTION_PX, 0f) }
        compose.awaitOrFail({ "the source is ${underlay.source}" }) { underlay.source == UnderlaySource.SystemBlur }

        compose.runOnUiThread { content.setLayerType(View.LAYER_TYPE_NONE, null) }
        SystemClock.sleep(SETTLE_MILLIS)

        assertEquals(UnderlaySource.SystemBlur, compose.runOnUiThread { underlay.source })
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun anEdgeOfAViewMovedToASoftwareLayerGivesTheSystemBlurBack() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
        val underlay = showView(View.LAYER_TYPE_NONE)
        compose.runOnUiThread { underlay.setEdge(EDGE_WIDTH_PX, REFRACTION_PX, 0f) }
        compose.awaitOrFail({ "the source is ${underlay.source}" }) { underlay.source == UnderlaySource.Snapshot }

        compose.runOnUiThread { content.setLayerType(View.LAYER_TYPE_SOFTWARE, null) }

        compose.awaitOrFail({ "the source is ${underlay.source}" }) { underlay.source == UnderlaySource.SystemBlur }
    }

    private fun assertRefractsAlongTheEdgeOnly(liveSnapshot: Boolean) {
        showOverlay(liveSnapshot)
        assertShows("the band under no edge", AT_THE_EDGE, BAND)

        edge = pixelEdge()

        assertShows("the edge", AT_THE_EDGE, INSIDE)
        assertShows("the left of the center", Offset(-BESIDE_THE_CENTER_PX, 0f), INSIDE)
        assertShows("the right of the center", Offset(BESIDE_THE_CENTER_PX, 0f), BEYOND_THE_CENTER)
    }

    private fun pixelEdge(dispersion: Float = 0f) =
        UnderlayEdge(EDGE_WIDTH_PX.toDp(), REFRACTION_PX.toDp(), 0f.toDp(), dispersion)

    private fun Float.toDp(): Dp = Dp(this / compose.density.density)

    private fun showOverlay(liveSnapshot: Boolean, shape: Shape? = null, cutout: UnderlayCutout? = null) {
        systemBlur.switchOff()
        compose.setContent {
            Host(cutout)
            inUndimmedDialog {
                Box(
                    Modifier
                        .size(OVERLAY_PX.toFloat().toDp())
                        .reportCenterOnScreen { center = it }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            rotationZ = rotation
                            compositingStrategy = compositing
                        }
                        .blurredUnderlay(
                            blurRadius = BLUR_PX.toDp(),
                            tint = Color.Transparent,
                            fallback = FALLBACK,
                            liveSnapshot = liveSnapshot,
                            shape = shape,
                            edge = edge,
                            cutout = cutout,
                            onSourceChange = { reported += it },
                        ),
                    Alignment.CenterStart,
                ) {
                    if (!childShift.isNaN()) {
                        Box(
                            Modifier
                                .size(CHILD_PX.toFloat().toDp())
                                .graphicsLayer { translationX = childShift }
                                .background(CHILD),
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Host(cutout: UnderlayCutout? = null) = Box(
        Modifier.fillMaxSize().drawBehind {
            val middle = size.width / 2
            val endOfTheBand = middle - OVERLAY_PX * scale / 2 + bandWidth
            drawRect(BAND, size = Size(endOfTheBand, size.height))
            drawRect(INSIDE, Offset(endOfTheBand, 0f), Size(middle - endOfTheBand, size.height))
            drawRect(BEYOND_THE_CENTER, Offset(middle, 0f), Size(middle, size.height))
        },
        Alignment.Center,
    ) {
        if (cutout != null) {
            Box(
                Modifier
                    .offset { IntOffset(-OVERLAY_PX / 2, 0) }
                    .size(CHILD_PX.toFloat().toDp())
                    .reportCenterOnScreen { target = it }
                    .underlayCutout(cutout),
            )
        }
    }

    private fun showView(layerType: Int): ViewUnderlay {
        compose.setContent { Host() }
        compose.waitForIdle()

        return compose.runOnUiThread {
            content = View(compose.activity).apply { setLayerType(layerType, null) }
            val underlay = content.blurredUnderlay(BLUR_PX, Color.Transparent.toArgb(), FALLBACK.toArgb())
            val dialog = Dialog(compose.activity).apply {
                setContentView(content, ViewGroup.LayoutParams(OVERLAY_PX, OVERLAY_PX))
                window?.setDimAmount(0f)
                window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                show()
            }
            content.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> center = content.centerOnScreen() }
            dismiss = dialog::dismiss
            underlay
        }
    }

    private fun Offset.turned(degrees: Float): Offset {
        val turn = Matrix().apply { rotateZ(degrees) }
        return turn.map(this)
    }

    private fun assertShows(name: String, fromTheCenter: Offset, expected: Color, center: () -> Offset? = { this.center }) =
        compose.awaitColor(expected, name, { "reported $reported" }) { center()?.plus(fromTheCenter.turned(rotation) * scale) }

    private companion object {
        val BAND = Color.Red
        val INSIDE = Color.Blue
        val BEYOND_THE_CENTER = Color.Green
        val RED_OF_THE_BAND_OVER_THE_INSIDE = Color.Magenta
        val CHILD = Color.White
        val FALLBACK = Color.Yellow
        const val OVERLAY_PX = 240
        const val BAND_PX = 32f
        const val BAND_BETWEEN_RED_AND_GREEN_PX = 48f
        const val EDGE_WIDTH_PX = 80f
        const val REFRACTION_PX = 64f
        const val BLUR_PX = 4f
        const val BESIDE_THE_CENTER_PX = 24f
        const val CHILD_PX = 16
        const val CORNER_PX = 80f
        const val SETTLE_MILLIS = 500L
        const val JUST_INSIDE_PX = 6f
        val AT_THE_EDGE = Offset(JUST_INSIDE_PX - OVERLAY_PX / 2f, 0f)
        val AT_THE_ROUND_CORNER = Offset(1f, 1f) *
            (CORNER_PX - (CORNER_PX - JUST_INSIDE_PX) * sqrt(0.5f) - OVERLAY_PX / 2f)
    }
}
