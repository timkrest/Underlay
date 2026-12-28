// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.timkrest.underlay.window.topLeftOnScreen
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class SteadyBlurTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private lateinit var upperPart: View
    private lateinit var overlay: View
    private lateinit var underlay: ViewUnderlay
    private var dialog: Dialog? = null

    @Before
    fun leaveTheSystemBlurOut() = systemBlur.switchOff()

    @After
    fun closeTheOverlay() {
        compose.runOnUiThread { dialog?.dismiss() }
    }

    @Test
    fun aSnapshotStaysPutWhileItsRadiusChanges() {
        showOverTheEdge(above = Color.Black, below = Color.White, liveSnapshot = false)

        assertTheEdgeStaysPut(RADIUS_STEPS) { step -> underlay.progress = 1f - step * PROGRESS_PER_STEP }
    }

    @Test
    fun aLiveSnapshotStaysPutWhileItsRadiusChanges() {
        showOverTheEdge(above = Color.Black, below = Color.White, liveSnapshot = true)

        assertTheEdgeStaysPut(RADIUS_STEPS) { step -> underlay.progress = 1f - step * PROGRESS_PER_STEP }
    }

    @Test
    fun aDarkPageStaysPutWhileTheRadiusChanges() {
        showOverTheEdge(above = Color.LightGray, below = Color.Black, liveSnapshot = true)

        assertTheEdgeStaysPut(RADIUS_STEPS) { step -> underlay.progress = 1f - step * PROGRESS_PER_STEP }
    }

    @Test
    fun aLiveSnapshotStaysPutWhileTheOverlayMoves() {
        showOverTheEdge(above = Color.Black, below = Color.White, liveSnapshot = true, overlayHeight = OVERLAY_PX)
        val start = compose.runOnUiThread {
            val edge = upperPart.topLeftOnScreen().y + upperPart.height
            (edge - OVERLAY_PX / 2 - overlay.topLeftOnScreen().y).toFloat()
        }

        assertTheEdgeStaysPut(MOVE_STEPS) { step -> overlay.translationY = start + step }
    }

    private fun assertTheEdgeStaysPut(steps: Int, change: (step: Int) -> Unit) {
        val positions = List(steps) { step ->
            compose.runOnUiThread { change(step) }
            SystemClock.sleep(SETTLE_MILLIS)
            shownEdge()
        }

        val drift = positions.max() - positions.min()
        assertTrue(drift < STEADY_PX, "the edge of a still host wandered by $drift px: $positions")
    }

    private fun shownEdge(): Double {
        val (x, edge) = compose.runOnUiThread { upperPart.topLeftOnScreen().let { it.x + upperPart.width / 2 to it.y + upperPart.height } }
        val screen = screenshot()
        val column = List(2 * REACH_PX) { Color(screen.getPixel(x, edge - REACH_PX + it)).green.toDouble() }
        val above = column.first()
        val below = column.last()

        return column.sumOf { (it - below) / (above - below) } - REACH_PX
    }

    private fun showOverTheEdge(above: Color, below: Color, liveSnapshot: Boolean, overlayHeight: Int = MATCH_PARENT) {
        compose.paintTheHostWindow(below)
        compose.runOnUiThread {
            upperPart = View(compose.activity).apply { setBackgroundColor(above.toArgb()) }
            val host = FrameLayout(compose.activity).apply { addView(upperPart, FrameLayout.LayoutParams(MATCH_PARENT, UPPER_PART_PX)) }
            compose.activity.setContentView(host)
        }
        compose.waitForIdle()
        compose.runOnUiThread {
            overlay = View(compose.activity)
            val content = FrameLayout(compose.activity)
            content.addView(overlay, ViewGroup.LayoutParams(MATCH_PARENT, overlayHeight))
            underlay = overlay.blurredUnderlay(RADIUS_PX, TRANSPARENT, Color.Yellow.toArgb(), liveSnapshot)
            dialog = Dialog(compose.activity).apply {
                setContentView(content)
                checkNotNull(window).run {
                    setDimAmount(0f)
                    setBackgroundDrawable(ColorDrawable(TRANSPARENT))
                    setLayout(MATCH_PARENT, MATCH_PARENT)
                }
                show()
            }
        }
        compose.awaitOrFail({ "no snapshot, the source is ${underlay.source}" }) {
            compose.runOnUiThread { underlay.source } == UnderlaySource.Snapshot
        }
        SystemClock.sleep(FADE_MILLIS)
    }

    private companion object {
        const val TRANSPARENT = android.graphics.Color.TRANSPARENT
        const val RADIUS_PX = 60f
        const val UPPER_PART_PX = 303
        const val OVERLAY_PX = 300
        const val REACH_PX = 110
        const val RADIUS_STEPS = 20
        const val PROGRESS_PER_STEP = 0.0137f
        const val MOVE_STEPS = 9
        const val STEADY_PX = 0.35
        const val SETTLE_MILLIS = 150L
        const val FADE_MILLIS = 600L
    }
}
