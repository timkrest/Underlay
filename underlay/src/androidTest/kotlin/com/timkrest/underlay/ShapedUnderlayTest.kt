// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull

@RunWith(AndroidJUnit4::class)
class ShapedUnderlayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private val shape: MutableState<Shape?> = mutableStateOf(CARD_SHAPE)
    private val edge: MutableState<UnderlayEdge?> = mutableStateOf(null)
    private var window: Window? = null
    private var rootView: View? = null

    @Before
    fun needsCrossWindowBlur() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
    }

    @Test
    fun aShapedTranslucentDialogBlursUnderItsWindow() {
        showInFullWindowDialog(translucent = true)

        awaitSource(UnderlaySource.SystemBlur)

        compose.runOnUiThread {
            val window = checkNotNull(window)
            val background = assertIs<GradientDrawable>(window.decorView.background)
            assertEquals(with(compose.density) { CORNER.toPx() }, background.cornerRadius)
            assertEquals(android.graphics.Color.TRANSPARENT, background.color?.defaultColor)
            assertFalse(window.hasBlurBehind(), "FLAG_BLUR_BEHIND would blur the whole screen around the shape")
        }
    }

    @Test
    fun aShapedCardDialogBlursUnderTheCard() {
        showInCardDialog(translucent = true)

        awaitSource(UnderlaySource.SystemBlur)

        compose.runOnUiThread {
            val window = checkNotNull(window)
            assertIs<GradientDrawable>(window.decorView.background)
            assertFalse(window.hasBlurBehind())
        }
    }

    @Test
    fun droppingTheShapeRestoresTheWindowBackground() {
        showInFullWindowDialog(translucent = true)
        awaitSource(UnderlaySource.SystemBlur)

        compose.runOnIdle { shape.value = null }

        compose.awaitOrFail({ "the window kept the rounded background" }) {
            compose.runOnUiThread { checkNotNull(window).decorView.background is ColorDrawable }
        }
        compose.awaitOrFail({ "the unshaped underlay never set FLAG_BLUR_BEHIND" }) {
            compose.runOnUiThread { checkNotNull(window).hasBlurBehind() }
        }
        assertEquals(UnderlaySource.SystemBlur, reported.last())
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    fun anEdgeTakesTheSnapshotWhileItIsSet() {
        showInCardDialog(translucent = true)
        awaitSource(UnderlaySource.SystemBlur)

        compose.runOnIdle { edge.value = UnderlayEdge() }
        awaitSource(UnderlaySource.Snapshot)

        compose.runOnIdle { edge.value = null }
        awaitSource(UnderlaySource.SystemBlur)
    }

    @Test
    @SdkSuppress(maxSdkVersion = Build.VERSION_CODES.S_V2)
    fun belowAndroid13AnEdgeLeavesTheSystemBlurAlone() {
        edge.value = UnderlayEdge()
        showInCardDialog(translucent = true)

        awaitSource(UnderlaySource.SystemBlur)
    }

    @Test
    fun turningSystemBlurOffRestoresTheWindowBackground() {
        showInFullWindowDialog(translucent = true)
        awaitSource(UnderlaySource.SystemBlur)

        systemBlur.switchOff()

        awaitSource(UnderlaySource.Snapshot)
        compose.runOnUiThread { assertIs<ColorDrawable>(checkNotNull(window).decorView.background) }
    }

    @Test
    fun aShapedDialogInAnOpaqueWindowUsesTheSnapshot() {
        showInCardDialog(translucent = false)

        awaitSource(UnderlaySource.Snapshot)

        assertFalse(UnderlaySource.SystemBlur in reported, "an opaque window has no background blur")
        compose.runOnUiThread { assertFalse(checkNotNull(window).hasBlurBehind()) }
    }

    @Test
    fun aShapedDialogSmallerThanItsWindowUsesTheSnapshot() {
        compose.activity.theme.applyStyle(android.R.style.Theme_Material_Panel, true)
        compose.setContent {
            Dialog(onDismissRequest = {}, properties = FULL_WINDOW) {
                window = dialogWindow()
                Box(Modifier.fillMaxSize()) { Box(Modifier.size(BACKDROP_SIZE).shapedUnderlay()) }
            }
        }

        awaitSource(UnderlaySource.Snapshot)

        assertFalse(UnderlaySource.SystemBlur in reported, "the window background would blur beyond the shape")
        compose.runOnUiThread { assertFalse(checkNotNull(window).hasBlurBehind()) }
    }

    @Test
    fun aShapedPopupUsesTheSnapshot() {
        compose.setContent {
            Popup {
                rootView = LocalView.current.rootView
                Box(Modifier.size(BACKDROP_SIZE).shapedUnderlay())
            }
        }

        awaitSource(UnderlaySource.Snapshot)

        assertFalse(UnderlaySource.SystemBlur in reported, "a popup has no blur limited to its shape")
        compose.runOnUiThread {
            val params = assertIs<WindowManager.LayoutParams>(checkNotNull(rootView).layoutParams)
            assertEquals(0, params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
    }

    private fun showInFullWindowDialog(translucent: Boolean) =
        showInDialog(translucent, FULL_WINDOW, Modifier.fillMaxSize())

    private fun showInCardDialog(translucent: Boolean) = showInDialog(translucent, DialogProperties(), Modifier.size(BACKDROP_SIZE))

    private fun showInDialog(translucent: Boolean, properties: DialogProperties, size: Modifier) {
        if (translucent) compose.activity.theme.applyStyle(android.R.style.Theme_Material_Panel, true)
        compose.setContent {
            Dialog(onDismissRequest = {}, properties = properties) {
                window = dialogWindow()
                Box(size.shapedUnderlay())
            }
        }
        compose.waitForIdle()
        assertNotNull(window, "a dialog owns a window")
    }

    private fun Modifier.shapedUnderlay(): Modifier = blurredUnderlay(
        blurRadius = 16.dp,
        tint = TINT,
        fallback = BEHIND_THE_BACKDROP,
        shape = shape.value,
        edge = edge.value,
        onSourceChange = { reported += it },
    )

    private fun awaitSource(source: UnderlaySource) {
        compose.awaitOrFail({ "never reached $source, reported $reported" }) { reported.lastOrNull() == source }
    }

    private fun Window.hasBlurBehind(): Boolean = attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0

    private companion object {
        val CORNER = 24.dp
        val CARD_SHAPE = RoundedCornerShape(CORNER)
        val FULL_WINDOW = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    }
}
