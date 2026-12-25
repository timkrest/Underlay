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
import androidx.core.content.getSystemService
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HostPannedByTheKeyboardTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private lateinit var field: EditText
    private lateinit var underlay: View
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

    private fun assertTheBackdropLinesUpWithTheHost(liveSnapshot: Boolean) {
        showTheOverlay(liveSnapshot)

        compose.awaitOrFail({ "the backdrop is ${backdropAndHostBesideIt()}, panned by ${pan()}" }) {
            val (backdrop, hostBesideIt) = backdropAndHostBesideIt()
            backdrop.matches(hostBesideIt.tinted(TINT))
        }
    }

    private fun backdropAndHostBesideIt(): Pair<Color, Color> {
        val center = compose.runOnUiThread {
            val (left, top) = IntArray(2).also(underlay::getLocationOnScreen)
            Offset(left + underlay.width / 2f, top + underlay.height / 2f)
        }
        val screen = screenshot()

        return screen.colorAt(center) to screen.colorAt(center.copy(x = BESIDE_THE_OVERLAY_PX))
    }

    private fun showAGradientHostWithAFieldAtTheBottom() = compose.runOnUiThread {
        val activity = compose.activity
        activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
        field = EditText(activity)
        val host = FrameLayout(activity).apply {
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

    private fun showTheOverlay(liveSnapshot: Boolean) = compose.runOnUiThread {
        val activity = compose.activity
        underlay = View(activity).apply {
            blurredUnderlay(BLUR_PX, TINT.toArgb(), Color.Yellow.toArgb(), liveSnapshot)
        }
        val content = FrameLayout(activity).apply {
            setBackgroundColor(BEHIND_THE_BACKDROP.toArgb())
            addView(underlay)
        }
        val popup = PopupWindow(content, OVERLAY_PX, OVERLAY_PX)
        popup.showAtLocation(activity.window.decorView, Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, OVERLAY_TOP_PX)
        dismiss = popup::dismiss
    }

    private fun inputMethodManager(): InputMethodManager = checkNotNull(compose.activity.getSystemService())

    private companion object {
        const val BLUR_PX = 16f
        const val FIELD_HEIGHT_PX = 120
        const val MIN_PAN_PX = 200
        const val PAN_POLL_MILLIS = 300L
        const val OVERLAY_PX = 120
        const val OVERLAY_TOP_PX = 300
        const val BESIDE_THE_OVERLAY_PX = 40f
    }
}
