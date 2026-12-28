// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.graphics.ColorFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaturatedUnderlayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private var dismiss: () -> Unit = {}
    private lateinit var underlay: ViewUnderlay

    @Before
    fun showTheSnapshotOnEveryDevice() = systemBlur.switchOff()

    @After
    fun closeTheOverlay() {
        compose.runOnUiThread { dismiss() }
    }

    @Test
    fun withoutSaturationTheSnapshotIsGray() = assertGrayWithoutSaturation(View.LAYER_TYPE_NONE)

    @Test
    fun withoutSaturationTheLiveSnapshotStaysGrayAsTheHostChanges() {
        val content = showInDialog(liveSnapshot = true, View.LAYER_TYPE_NONE)
        compose.runOnUiThread { underlay.saturation = 0f }
        awaitColor(HOST_IN_GRAY) { content.centerOnScreen() }

        compose.paintTheHostWindow(OTHER_HOST)

        awaitColor(OTHER_HOST_IN_GRAY) { content.centerOnScreen() }
    }

    @Test
    fun withoutSaturationTheSnapshotOnASoftwareLayerIsGray() = assertGrayWithoutSaturation(View.LAYER_TYPE_SOFTWARE)

    @Test
    fun theColorFilterOfTheCallerStaysOnTheSnapshot() = assertColorFilterStays(liveSnapshot = false, View.LAYER_TYPE_NONE)

    @Test
    fun theColorFilterOfTheCallerStaysOnTheLiveSnapshot() = assertColorFilterStays(liveSnapshot = true, View.LAYER_TYPE_NONE)

    @Test
    fun theColorFilterOfTheCallerStaysOnASoftwareLayer() =
        assertColorFilterStays(liveSnapshot = false, View.LAYER_TYPE_SOFTWARE)

    @Test
    fun theModifierSaturatesItsSnapshot() {
        val saturation = mutableFloatStateOf(1f)
        var center = Offset.Unspecified
        compose.paintTheHostWindow(HOST)
        compose.setContent {
            Box(Modifier.fillMaxSize())
            inUndimmedDialog {
                Box(
                    Modifier
                        .size(BACKDROP_SIZE)
                        .reportCenterOnScreen { center = it }
                        .blurredUnderlay(16.dp, Color.Transparent, FALLBACK, saturation = saturation.floatValue),
                )
            }
        }
        awaitColor(HOST) { center }

        compose.runOnIdle { saturation.floatValue = 0f }

        awaitColor(HOST_IN_GRAY) { center }
    }

    private fun assertGrayWithoutSaturation(layerType: Int) {
        val content = showInDialog(liveSnapshot = false, layerType)
        compose.runOnUiThread { underlay.saturation = 1f }
        awaitColor(HOST) { content.centerOnScreen() }

        compose.runOnUiThread { underlay.saturation = 0f }

        awaitColor(HOST_IN_GRAY) { content.centerOnScreen() }
    }

    private fun assertColorFilterStays(liveSnapshot: Boolean, layerType: Int) {
        val content = showInDialog(liveSnapshot, layerType)
        compose.runOnUiThread {
            underlay.saturation = 0f
            content.background.colorFilter = ONLY_RED
        }

        awaitColor(HOST_IN_GRAY.copy(green = 0f, blue = 0f)) { content.centerOnScreen() }
    }

    private fun showInDialog(liveSnapshot: Boolean, layerType: Int): View {
        compose.setContent { Box(Modifier.fillMaxSize()) }
        compose.paintTheHostWindow(HOST)
        compose.waitForIdle()

        return compose.runOnUiThread {
            val content = View(compose.activity).apply { setLayerType(layerType, null) }
            underlay = content.blurredUnderlay(BLUR_PX, Color.Transparent.toArgb(), FALLBACK.toArgb(), liveSnapshot)
            val frame = FrameLayout(compose.activity).apply {
                setBackgroundColor(BEHIND_THE_BACKDROP.toArgb())
                addView(content, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            val dialog = Dialog(compose.activity).apply {
                setContentView(frame, ViewGroup.LayoutParams(CONTENT_PX, CONTENT_PX))
                window?.setDimAmount(0f)
                window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                show()
            }
            dismiss = dialog::dismiss
            content
        }
    }

    private fun awaitColor(expected: Color, at: () -> Offset) {
        var shown: Color? = null
        compose.awaitOrFail({ "the snapshot never turned $expected, it shows $shown" }) {
            shown = screenshot().colorAt(compose.runOnUiThread(at))
            shown?.matches(expected) == true
        }
    }

    private companion object {
        val HOST = Color.Red
        val HOST_IN_GRAY = Color(0xFF363636)
        val OTHER_HOST = Color.Green
        val OTHER_HOST_IN_GRAY = Color(0xFFB6B6B6)
        val FALLBACK = Color.Yellow
        val ONLY_RED: ColorFilter = PorterDuffColorFilter(android.graphics.Color.RED, PorterDuff.Mode.MULTIPLY)
        const val CONTENT_PX = 240
        const val BLUR_PX = 16f
    }
}
