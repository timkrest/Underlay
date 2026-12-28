// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.timkrest.underlay.snapshot.LiveHost
import com.timkrest.underlay.window.topLeftOnScreen
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.S)
class WeakLiveBlurTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private lateinit var rightHalf: View
    private lateinit var overlay: View
    private var dialog: Dialog? = null

    @Before
    fun showTheHost() {
        systemBlur.switchOff()
        compose.paintTheHostWindow(BEHIND_THE_HALVES)
        compose.runOnUiThread {
            val activity = compose.activity
            val halves = LinearLayout(activity)
            rightHalf = View(activity).apply { setBackgroundColor(RIGHT.toArgb()) }
            val leftHalf = View(activity).apply { setBackgroundColor(LEFT.toArgb()) }
            for (half in listOf(leftHalf, rightHalf)) halves.addView(half, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
            activity.setContentView(halves)
        }
        compose.waitForIdle()
    }

    @After
    fun closeTheOverlay() {
        compose.runOnUiThread { dialog?.dismiss() }
    }

    @Test
    fun aHostUnderAFadingOverlayFadesAsAWhole() {
        val underlay = showOverTheSeam(blurRadius = STRONG_RADIUS_PX)

        for (progress in listOf(0.02f, 0.04f, 0.05f)) {
            val shown = shownAt(underlay, progress, fromTheSeam = FAR_FROM_THE_SEAM_PX)
            assertTrue(shown.matches(RIGHT), "at progress $progress the host shows as $shown")
        }
    }

    @Test
    fun theWeakestRadiusSoftensTheHost() {
        val underlay = showOverTheSeam(blurRadius = 1f)

        val shown = shownAt(underlay, progress = 1f, fromTheSeam = 0)

        assertTrue(shown.red > NOTICEABLE && shown.blue > NOTICEABLE, "the seam stayed sharp: $shown")
    }

    @Test
    fun withoutARadiusTheHostStaysSharpThroughAGesture() {
        val underlay = showOverTheSeam(blurRadius = 0f)

        for (progress in listOf(0.5f, 0.9f, 1f)) {
            val before = shownAt(underlay, progress, fromTheSeam = -1)
            val after = shownAt(underlay, progress, fromTheSeam = 0)
            assertTrue(before.matches(LEFT) && after.matches(RIGHT), "at progress $progress the seam is $before, then $after")
        }
    }

    private fun shownAt(underlay: ViewUnderlay, progress: Float, fromTheSeam: Int): Color {
        compose.runOnUiThread { underlay.progress = progress }
        SystemClock.sleep(SETTLE_MILLIS)
        val point = compose.runOnUiThread { Offset(rightHalf.topLeftOnScreen().x.toFloat() + fromTheSeam, overlay.centerOnScreen().y) }

        return screenshot().colorAt(point)
    }

    private fun showOverTheSeam(blurRadius: Float): ViewUnderlay {
        val underlay = compose.runOnUiThread {
            overlay = View(compose.activity)
            val underlay = overlay.blurredUnderlay(blurRadius, TRANSPARENT, FALLBACK.toArgb(), liveSnapshot = true)
            dialog = Dialog(compose.activity).apply {
                window?.setDimAmount(0f)
                window?.setBackgroundDrawable(ColorDrawable(TRANSPARENT))
                setContentView(overlay, ViewGroup.LayoutParams(OVERLAY_PX, OVERLAY_PX))
                show()
            }
            underlay
        }
        compose.awaitOrFail({ "the host is not drawn live, the source is ${underlay.source}" }) {
            compose.runOnUiThread { (overlay.background as? UnderlayDrawable)?.controller?.image is LiveHost }
        }
        SystemClock.sleep(SETTLE_MILLIS)
        return underlay
    }

    private companion object {
        val LEFT = Color.Red
        val RIGHT = Color.Blue
        val BEHIND_THE_HALVES = Color.Green
        val FALLBACK = Color.Yellow
        const val TRANSPARENT = android.graphics.Color.TRANSPARENT
        const val STRONG_RADIUS_PX = 48f
        const val OVERLAY_PX = 240
        const val FAR_FROM_THE_SEAM_PX = 80
        const val NOTICEABLE = 0.1f
        const val SETTLE_MILLIS = 400L
    }
}
