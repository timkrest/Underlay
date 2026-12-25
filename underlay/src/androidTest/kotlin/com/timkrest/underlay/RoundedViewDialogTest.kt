// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.doOnAttach
import androidx.core.view.updateLayoutParams
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class RoundedViewDialogTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private val frames = CopyOnWriteArrayList<Frame>()
    private lateinit var content: View
    private lateinit var underlay: ViewUnderlay
    private lateinit var dialog: Dialog

    private data class Frame(val source: UnderlaySource?, val hasRoundedBackground: Boolean, val height: Int)

    @Before
    fun needsCrossWindowBlur() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
    }

    @After
    fun closeTheDialog() {
        if (::dialog.isInitialized) compose.runOnUiThread { dialog.dismiss() }
    }

    @Test
    fun theFirstFrameHasTheSystemBlur() {
        showDialog()

        compose.awaitOrFail({ "the dialog was never drawn, reported $reported" }) { frames.isNotEmpty() }

        assertEquals(Frame(UnderlaySource.SystemBlur, hasRoundedBackground = true, INITIAL_HEIGHT_PX), frames.first())
    }

    @Test
    fun anUnderlayOnAShownViewHasTheSystemBlurByItsFirstFrame() {
        showDialog()
        awaitSystemBlur()
        reported.clear()

        compose.runOnUiThread {
            installUnderlay()
            underlay.overlayWindow = dialog.window
        }
        awaitSystemBlur()

        assertEquals(listOf(UnderlaySource.SystemBlur), reported)
    }

    @Test
    fun aResizeKeepsTheSystemBlurInEveryFrame() {
        showDialog()
        awaitSystemBlur()
        reported.clear()
        frames.clear()

        val heights = (1..RESIZES).map { INITIAL_HEIGHT_PX + it * RESIZE_STEP_PX }
        heights.forEach { height ->
            compose.runOnUiThread { content.updateLayoutParams { this.height = height } }
            compose.awaitOrFail({ "no frame of $height px, drawn $frames" }) { frames.lastOrNull()?.height == height }
        }

        assertEquals(emptyList(), reported, "the resize changed the source")
        assertEquals(emptyList(), frames.filterNot { it.source == UnderlaySource.SystemBlur && it.hasRoundedBackground })
    }

    @Test
    fun aNewCornerRadiusReachesTheWindow() {
        showDialog()
        awaitSystemBlur()
        reported.clear()

        compose.runOnUiThread { underlay.cornerRadius = OTHER_CORNER_PX }

        compose.awaitOrFail({ "the window kept its old corners" }) {
            compose.runOnUiThread { dialog.window?.roundedBackground()?.cornerRadius } == OTHER_CORNER_PX
        }
        assertEquals(emptyList(), reported)
    }

    private fun showDialog() = compose.runOnUiThread {
        content = View(compose.activity)
        installUnderlay()
        content.doOnAttach { view -> view.viewTreeObserver.addOnDrawListener { frames += currentFrame() } }
        val root = FrameLayout(compose.activity).apply { addView(content, CONTENT_WIDTH_PX, INITIAL_HEIGHT_PX) }
        dialog = Dialog(compose.activity, android.R.style.Theme_Material_Panel).apply {
            setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            underlay.overlayWindow = window
            show()
        }
    }

    private fun installUnderlay() {
        underlay = content.blurredUnderlay(
            blurRadius = BLUR_PX,
            tint = TINT.toArgb(),
            fallback = BEHIND_THE_BACKDROP.toArgb(),
            onSourceChange = { reported += it },
        )
        underlay.cornerRadius = CORNER_PX
    }

    private fun awaitSystemBlur() {
        compose.awaitOrFail({ "no system blur under the rounded view, reported $reported" }) {
            reported.lastOrNull() == UnderlaySource.SystemBlur
        }
        compose.waitForIdle()
    }

    private fun currentFrame() = Frame(underlay.source, dialog.window?.roundedBackground() != null, content.height)

    private fun Window.roundedBackground(): GradientDrawable? = decorView.background as? GradientDrawable

    private companion object {
        const val CONTENT_WIDTH_PX = 240
        const val INITIAL_HEIGHT_PX = 240
        const val RESIZES = 5
        const val RESIZE_STEP_PX = 40
        const val CORNER_PX = 32f
        const val OTHER_CORNER_PX = 12f
        const val BLUR_PX = 16f
    }
}
