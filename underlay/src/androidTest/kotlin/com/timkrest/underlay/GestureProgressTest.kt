// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class GestureProgressTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private var progress by mutableFloatStateOf(0f)
    private var window: Window? = null
    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private val compositions = AtomicInteger()
    private val draws = AtomicInteger()

    @Volatile
    private var centerOnScreen: Offset? = null

    @Test
    fun theSnapshotFollowsTheGesture() = assertFollowsTheGesture(liveSnapshot = false)

    @Test
    fun theLiveSnapshotFollowsTheGesture() = assertFollowsTheGesture(liveSnapshot = true)

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.S)
    fun theWindowBlurFollowsTheGesture() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
        showDialog(liveSnapshot = false)
        awaitSource(UnderlaySource.SystemBlur)
        assertEquals(0, windowBlurRadius())

        progress = 0.5f

        compose.awaitOrFail({ "the window blurs by ${windowBlurRadius()}" }) { windowBlurRadius() == RADIUS_PX / 2 }
    }

    @Test
    fun aGestureAtRestDrawsNothing() {
        systemBlur.switchOff()
        showDialog(liveSnapshot = false)
        awaitSource(UnderlaySource.Snapshot)
        settle()
        val drawn = draws.get()

        settle()

        assertEquals(drawn, draws.get(), "an overlay with nothing to show kept drawing")
    }

    @Test
    fun aViewFollowsTheGesture() {
        systemBlur.switchOff()
        compose.setContent { Box(Modifier.fillMaxSize().background(HOST)) }
        lateinit var underlay: ViewUnderlay
        lateinit var content: View
        lateinit var dialog: Dialog
        compose.runOnUiThread {
            content = View(compose.activity)
            underlay = content.blurredUnderlay(RADIUS_PX.toFloat(), TINT.toArgb(), Color.Yellow.toArgb()) { reported += it }
            underlay.progress = 0f
            dialog = Dialog(compose.activity).apply {
                window?.setDimAmount(0f)
                window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                setContentView(content, ViewGroup.LayoutParams(VIEW_PX, VIEW_PX))
                show()
            }
        }
        awaitSource(UnderlaySource.Snapshot)
        settle()
        centerOnScreen = compose.runOnUiThread { content.centerOnScreen() }
        assertShows(HOST)

        compose.runOnUiThread { underlay.progress = 1f }
        assertShows(HOST.tinted(TINT))

        compose.runOnUiThread { dialog.dismiss() }
    }

    private fun assertFollowsTheGesture(liveSnapshot: Boolean) {
        systemBlur.switchOff()
        showDialog(liveSnapshot)
        awaitSource(UnderlaySource.Snapshot)
        settle()
        assertShows(HOST)
        val composed = compositions.get()

        progress = 0.5f
        assertShows(HOST.tinted(TINT.copy(alpha = TINT.alpha / 2)))

        progress = 1f
        assertShows(HOST.tinted(TINT))
        assertEquals(composed, compositions.get(), "the gesture recomposed the overlay")
    }

    private fun showDialog(liveSnapshot: Boolean) = compose.setContent {
        Box(Modifier.fillMaxSize().background(HOST))
        inUndimmedDialog {
            window = dialogWindow()
            compositions.incrementAndGet()
            Box(
                Modifier
                    .size(BACKDROP_SIZE)
                    .reportCenterOnScreen { centerOnScreen = it }
                    .blurredUnderlay(
                        blurRadius = (RADIUS_PX / compose.density.density).dp,
                        tint = TINT,
                        fallback = Color.Yellow,
                        liveSnapshot = liveSnapshot,
                        progress = { progress },
                        onSourceChange = { reported += it },
                    )
                    .drawBehind { draws.incrementAndGet() },
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun windowBlurRadius(): Int = compose.runOnUiThread { checkNotNull(window).attributes.blurBehindRadius }

    private fun awaitSource(source: UnderlaySource) {
        compose.awaitOrFail({ "no $source, reported $reported" }) { reported.lastOrNull() == source }
    }

    private fun assertShows(expected: Color) {
        var shown: Color? = null
        compose.awaitOrFail({ "expected $expected, the screen shows $shown" }) {
            shown = centerOnScreen?.let { screenshot().colorAt(it) }
            shown?.matches(expected) == true
        }
    }

    private fun settle() {
        compose.waitForIdle()
        SystemClock.sleep(SETTLE_MILLIS)
    }

    private companion object {
        val HOST = Color.Red
        const val RADIUS_PX = 48
        const val VIEW_PX = 400
        const val SETTLE_MILLIS = 500L
    }
}
