// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
class BorderedUnderlayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private var border by mutableStateOf<UnderlayBorder?>(null)
    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private var center: Offset? = null

    @Test
    fun overASnapshotTheBorderDodgesTheTintedHost() {
        systemBlur.switchOff()
        border = pixelBorder()
        showOverlay(COLORFUL)

        assertShows("the border", ON_THE_BORDER, COLORFUL.tinted(SHADE).dodged())
        assertShows("the inside", INSIDE, COLORFUL.tinted(SHADE))
    }

    @Test
    fun overASnapshotThatShowsThroughTheBorderStillBrightens() {
        systemBlur.switchOff()
        border = pixelBorder()
        showOverlay(LIGHT, progress = { 0.5f })
        awaitSource(UnderlaySource.Snapshot)

        val inside = LIGHT.tinted(SHADE.halved())
        val underTheSnapshot = inside.tinted(WHITE_STROKE.halved())
        val onTheSnapshot = inside.tinted(inside.dodged().copy(alpha = 0.5f))
        assertShows("the border", ON_THE_BORDER, underTheSnapshot.tinted(onTheSnapshot.copy(alpha = 0.5f)))
        assertShows("the inside", INSIDE, inside)
    }

    @Test
    fun underTheSystemBlurTheBorderBrightensAndKeepsTheSource() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
        showOverlay(LIGHT)
        awaitSource(UnderlaySource.SystemBlur)

        border = pixelBorder()

        assertShows("the border", ON_THE_BORDER, LIGHT.tinted(SHADE).tinted(WHITE_STROKE))
        assertShows("the inside", INSIDE, LIGHT.tinted(SHADE))
        assertEquals(UnderlaySource.SystemBlur, reported.last())
    }

    @Test
    fun aCutoutHasNoBorderInItOrAroundIt() {
        systemBlur.switchOff()
        border = pixelBorder()
        showOverlay(COLORFUL, cutout = UnderlayCutout())

        assertShows("the border above the cutout", ON_THE_BORDER - Offset(0f, CUTOUT_PX.toFloat()), COLORFUL.tinted(SHADE).dodged())
        assertShows("the border in the cutout", ON_THE_BORDER, COLORFUL)
        assertShows("the side of the cutout", INSIDE, COLORFUL.tinted(SHADE))
    }

    @Test
    fun aShapeOfOverlappingPartsHasNoBorderBetweenThem() {
        systemBlur.switchOff()
        border = pixelBorder()
        showOverlay(COLORFUL, shape = HALVES_OVERLAPPING_IN_THE_CENTER)

        assertShows("the border", ON_THE_BORDER, COLORFUL.tinted(SHADE).dodged())
        assertShows("the overlap", Offset.Zero, COLORFUL.tinted(SHADE))
    }

    private fun showOverlay(
        host: Color,
        shape: Shape? = null,
        cutout: UnderlayCutout? = null,
        progress: (() -> Float)? = null,
    ) = compose.setContent {
        Box(Modifier.fillMaxSize().background(host), Alignment.Center) {
            if (cutout != null) {
                Box(
                    Modifier
                        .offset { IntOffset(-OVERLAY_PX / 2, 0) }
                        .size(CUTOUT_PX.toDp())
                        .underlayCutout(cutout),
                )
            }
        }
        inUndimmedDialog {
            Box(
                Modifier
                    .size(OVERLAY_PX.toDp())
                    .reportCenterOnScreen { center = it }
                    .blurredUnderlay(
                        blurRadius = BLUR_SHOWING_THE_HOST_THROUGH_HALFWAY_PX.toDp(),
                        tint = SHADE,
                        fallback = Color.Yellow,
                        shape = shape,
                        border = border,
                        progress = progress,
                        cutout = cutout,
                        onSourceChange = { reported += it },
                    ),
            )
        }
    }

    private fun pixelBorder() = UnderlayBorder(BORDER_PX.toDp(), BRIGHTENING)

    private fun Int.toDp(): Dp = Dp(this / compose.density.density)

    private fun Color.dodged(): Color = Color(
        red = (red / (1f - BRIGHTENING)).coerceAtMost(1f),
        green = (green / (1f - BRIGHTENING)).coerceAtMost(1f),
        blue = (blue / (1f - BRIGHTENING)).coerceAtMost(1f),
    )

    private fun Color.halved(): Color = copy(alpha = alpha / 2)

    private fun awaitSource(source: UnderlaySource) = compose.awaitLast(reported, source)

    private fun assertShows(name: String, fromTheCenter: Offset, expected: Color) =
        compose.awaitColor(expected, name, { "reported $reported" }) { center?.plus(fromTheCenter) }

    private companion object {
        val COLORFUL = Color(0xFFC08040)
        val LIGHT = Color(0xFFF0F0F0)
        val SHADE = Color.Black.copy(alpha = 0.4f)
        const val BRIGHTENING = 0.4f
        val WHITE_STROKE = Color.White.copy(alpha = BRIGHTENING)
        val HALVES_OVERLAPPING_IN_THE_CENTER = GenericShape { size, _ ->
            addRect(Rect(0f, 0f, size.width / 2 + BORDER_PX / 2, size.height))
            addRect(Rect(size.width / 2 - BORDER_PX / 2, 0f, size.width, size.height))
        }
        const val OVERLAY_PX = 240
        const val BORDER_PX = 12
        const val CUTOUT_PX = 48
        const val BLUR_SHOWING_THE_HOST_THROUGH_HALFWAY_PX = 4
        val ON_THE_BORDER = Offset((BORDER_PX - OVERLAY_PX) / 2f, 0f)
        val INSIDE = Offset((CUTOUT_PX + BORDER_PX - OVERLAY_PX) / 2f, 0f)
    }
}
