// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.PopupWindow
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class LuminanceTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private var hostColor by mutableStateOf(Color.White)
    private var tint by mutableStateOf(Color.Transparent)
    private val state = UnderlayState()
    private val luminances = CopyOnWriteArrayList<Float>()

    @Test
    fun aSnapshotReportsTheHostUnderItsTint() {
        systemBlur.switchOff()
        showOverlay(inDialog)
        awaitLuminance(1f)

        tint = Color.Black.copy(alpha = 0.5f)

        awaitLuminance(Color(0.5f, 0.5f, 0.5f).luminance())
    }

    @Test
    fun aRefreshedSnapshotReportsTheHostAnew() {
        systemBlur.switchOff()
        showOverlay(inDialog)
        awaitLuminance(1f)

        hostColor = Color.Black
        compose.runOnIdle { state.refresh() }

        awaitLuminance(0f)
    }

    @Test
    fun aLiveSnapshotReportsTheHostAsItChanges() {
        systemBlur.switchOff()
        showOverlay(inPopup, liveSnapshot = true)
        awaitLuminance(1f)

        hostColor = Color.Black

        awaitLuminance(0f)
    }

    @Test
    fun theSystemBlurReportsTheHostAsItChanges() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
        showOverlay(inPopup)
        awaitLuminance(1f)

        hostColor = Color.Black

        awaitLuminance(0f)
        compose.runOnIdle { check(state.source == UnderlaySource.SystemBlur) { "the source turned ${state.source}" } }
    }

    @Test
    fun aHostTurningSecureUnderTheSystemBlurIsNoLongerReported() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
        showOverlay(inInsecurePopup)
        awaitLuminance(1f)

        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        hostColor = Color.Black
        SystemClock.sleep(LONGER_THAN_A_MEASUREMENT_MILLIS)
        tint = Color.Black.copy(alpha = 0.5f)
        SystemClock.sleep(LONGER_THAN_A_MEASUREMENT_MILLIS)

        assertEquals(1f, luminances.last(), TOLERANCE, "reported $luminances")
    }

    @Test
    fun aNewListenerOfAViewHearsTheLuminanceToo() {
        val underlay = compose.runOnUiThread {
            View(compose.activity).also(compose.activity::setContentView)
                .blurredUnderlay(BLUR_PX, Color.Transparent.toArgb(), FALLBACK.toArgb())
        }
        compose.runOnUiThread { underlay.onLuminanceChange = ViewUnderlay.OnLuminanceChangeListener { luminances += it } }
        awaitLuminance(FALLBACK.luminance())
        luminances.clear()

        compose.runOnUiThread { underlay.onLuminanceChange = ViewUnderlay.OnLuminanceChangeListener { luminances += it } }

        awaitLuminance(FALLBACK.luminance())
    }

    @Test
    fun aViewUnderlayRemovedByItsSourceListenerReportsNothing() {
        var isRemoved = false
        compose.runOnUiThread {
            lateinit var underlay: ViewUnderlay
            underlay = View(compose.activity).also(compose.activity::setContentView)
                .blurredUnderlay(BLUR_PX, Color.Transparent.toArgb(), FALLBACK.toArgb()) {
                    underlay.remove()
                    isRemoved = true
                }
            underlay.onLuminanceChange = ViewUnderlay.OnLuminanceChangeListener { luminances += it }
        }

        compose.awaitOrFail({ "the source was not reported" }) { isRemoved }

        assertEquals(emptyList(), compose.runOnIdle { luminances.toList() })
    }

    @Test
    fun theFallbackReportsItsOwnColor() {
        showOverlay({ content -> content() })

        awaitLuminance(FALLBACK.luminance())
    }

    @Test
    fun aMovedViewReportsTheHostUnderItsNewPlace() {
        systemBlur.switchOff()
        compose.setContent {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().background(Color.White))
                Box(Modifier.weight(1f).fillMaxHeight().background(Color.Black))
            }
        }
        compose.waitForIdle()
        val popup = compose.runOnUiThread {
            val content = View(compose.activity)
            content.blurredUnderlay(BLUR_PX, Color.Transparent.toArgb(), FALLBACK.toArgb()).onLuminanceChange =
                ViewUnderlay.OnLuminanceChangeListener { luminances += it }
            PopupWindow(content, CONTENT_PX, CONTENT_PX).apply {
                showAtLocation(compose.activity.window.decorView, Gravity.TOP or Gravity.LEFT, 0, CONTENT_PX)
            }
        }
        awaitLuminance(1f)

        compose.runOnUiThread { popup.update(compose.activity.window.decorView.width - CONTENT_PX, CONTENT_PX, -1, -1) }

        awaitLuminance(0f)
        compose.runOnUiThread { popup.dismiss() }
    }

    private fun showOverlay(overlay: Overlay, liveSnapshot: Boolean = false) = compose.setContent {
        Box(Modifier.fillMaxSize().background(hostColor))
        overlay {
            Box(
                Modifier
                    .size(BACKDROP_SIZE)
                    .blurredUnderlay(
                        blurRadius = 16.dp,
                        tint = tint,
                        fallback = FALLBACK,
                        liveSnapshot = liveSnapshot,
                        state = state,
                        onLuminanceChange = { luminances += it },
                    ),
            )
        }
    }

    private fun awaitLuminance(expected: Float) =
        compose.awaitOrFail({ "expected a luminance of $expected, reported $luminances from ${state.source}" }) {
            luminances.lastOrNull()?.let { abs(it - expected) <= TOLERANCE } == true
        }

    private companion object {
        val FALLBACK = Color(0xFF808080)
        val inInsecurePopup: Overlay = { content ->
            Popup(properties = PopupProperties(securePolicy = SecureFlagPolicy.SecureOff)) { content() }
        }
        const val LONGER_THAN_A_MEASUREMENT_MILLIS = 1_500L
        const val BLUR_PX = 16f
        const val CONTENT_PX = 120
        const val TOLERANCE = 0.02f
    }
}
