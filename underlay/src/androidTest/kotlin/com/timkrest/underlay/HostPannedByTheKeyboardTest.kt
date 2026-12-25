// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.PopupWindow
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class HostPannedByTheKeyboardTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    @get:Rule
    val softKeyboard = SoftKeyboardRule()

    private val overlaySide = 60.dp.roundToPx()
    private val overlayTop = 100.dp.roundToPx()
    private val besideTheOverlay = 20.dp.roundToPx().toFloat()
    private val cutoutSide = 20.dp.roundToPx()
    private lateinit var field: EditText
    private lateinit var host: FrameLayout
    private lateinit var underlay: View
    private lateinit var viewUnderlay: ViewUnderlay
    private var dismiss: () -> Unit = {}

    @Before
    fun panTheHost() {
        systemBlur.switchOff()
        showAGradientHostWithAFieldAtTheBottom()
        openTheKeyboard()
    }

    @After
    fun closeTheOverlayAndTheKeyboard() {
        compose.runOnUiThread {
            dismiss()
            inputMethodManager().hideSoftInputFromWindow(field.windowToken, 0)
        }
    }

    @Test
    fun aSnapshotLinesUpWithThePannedHost() = assertTheBackdropLinesUpWithTheHost(liveSnapshot = false)

    @Test
    fun aLiveSnapshotLinesUpWithThePannedHost() = assertTheBackdropLinesUpWithTheHost(liveSnapshot = true)

    @Test
    fun aCutoutLinesUpWithThePannedHost() {
        showTheOverlay(liveSnapshot = false, behindTheUnderlay = Color.Transparent)
        cutOutTheHostBehindTheOverlayCenter()

        compose.awaitOrFail({ "the cutout shows ${backdropAndHostBesideIt()}, panned by ${pan()}" }) {
            val (cutout, hostBesideIt) = backdropAndHostBesideIt()
            val (aboveTheCutout, hostBesideThat) = backdropAndHostBesideIt(dy = -cutoutSide.toFloat())
            cutout.matches(hostBesideIt) && aboveTheCutout.matches(hostBesideThat.tinted(TINT))
        }
    }

    private fun cutOutTheHostBehindTheOverlayCenter() = compose.runOnUiThread {
        val overlayCenter = underlay.centerOnScreen()
        val (hostLeft, hostTop) = IntArray(2).also(host::getLocationOnScreen)
        val target = View(compose.activity)
        val position = FrameLayout.LayoutParams(cutoutSide, cutoutSide).apply {
            leftMargin = overlayCenter.x.roundToInt() - hostLeft - cutoutSide / 2
            topMargin = overlayCenter.y.roundToInt() - hostTop - cutoutSide / 2
        }
        host.addView(target, position)
        viewUnderlay.setCutout(target)
    }

    private fun assertTheBackdropLinesUpWithTheHost(liveSnapshot: Boolean) {
        showTheOverlay(liveSnapshot)

        compose.awaitOrFail({ "the backdrop is ${backdropAndHostBesideIt()}, panned by ${pan()}" }) {
            val (backdrop, hostBesideIt) = backdropAndHostBesideIt()
            backdrop.matches(hostBesideIt.tinted(TINT))
        }
    }

    private fun backdropAndHostBesideIt(dy: Float = 0f): Pair<Color, Color> {
        val center = compose.runOnUiThread {
            val (left, top) = IntArray(2).also(underlay::getLocationOnScreen)
            Offset(left + underlay.width / 2f, top + underlay.height / 2f + dy)
        }
        val screen = screenshot()

        return screen.colorAt(center) to screen.colorAt(center.copy(x = besideTheOverlay))
    }

    private fun showAGradientHostWithAFieldAtTheBottom() = compose.runOnUiThread {
        val activity = compose.activity
        activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
        field = EditText(activity)
        host = FrameLayout(activity).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.Black.toArgb(), Color.Red.toArgb()),
            )
            addView(field, FrameLayout.LayoutParams(MATCH_PARENT, FIELD_HEIGHT_PX, Gravity.BOTTOM))
        }
        activity.setContentView(host)
    }

    private fun openTheKeyboard() {
        var lastPan = 0
        compose.awaitOrFail({ "the keyboard never panned the host" }) {
            compose.runOnUiThread {
                field.requestFocus()
                inputMethodManager().showSoftInput(field, 0)
            }
            Thread.sleep(PAN_POLL_MILLIS)
            val pan = pan()
            val isSettled = pan >= MIN_PAN_PX && pan == lastPan
            lastPan = pan
            isSettled
        }
    }

    private fun pan(): Int = compose.runOnUiThread {
        val (_, top) = IntArray(2).also(compose.activity.window.decorView::getLocationInWindow)
        -top
    }

    private fun showTheOverlay(liveSnapshot: Boolean, behindTheUnderlay: Color = BEHIND_THE_BACKDROP) = compose.runOnUiThread {
        val activity = compose.activity
        underlay = View(activity).apply {
            viewUnderlay = blurredUnderlay(BLUR_PX, TINT.toArgb(), Color.Yellow.toArgb(), liveSnapshot)
        }
        val content = FrameLayout(activity).apply {
            setBackgroundColor(behindTheUnderlay.toArgb())
            addView(underlay)
        }
        val popup = PopupWindow(content, overlaySide, overlaySide)
        popup.showAtLocation(activity.window.decorView, Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, overlayTop)
        dismiss = popup::dismiss
    }

    private fun Dp.roundToPx(): Int = with(compose.density) { roundToPx() }

    private fun inputMethodManager(): InputMethodManager = checkNotNull(compose.activity.getSystemService())

    private companion object {
        const val BLUR_PX = 16f
        const val FIELD_HEIGHT_PX = 120
        const val MIN_PAN_PX = 200
        const val PAN_POLL_MILLIS = 300L
    }
}
