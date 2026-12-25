// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.PopupWindow
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
class ReshownPopupWindowTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private val underlay = UnderlayState()
    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private var hostColor by mutableStateOf(Color.Red)
    private var hasUnderlay by mutableStateOf(true)
    private var progress by mutableFloatStateOf(1f)
    private lateinit var content: ComposeView
    private lateinit var popup: PopupWindow

    @Volatile
    private var centerOnScreen: Offset? = null

    @Before
    fun createThePopup() {
        compose.setContent { Box(Modifier.fillMaxSize().background(hostColor)) }
        compose.runOnUiThread {
            content = ComposeView(compose.activity).apply {
                setViewTreeLifecycleOwner(compose.activity)
                setViewTreeSavedStateRegistryOwner(compose.activity)
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(compose.activity))
                setContent {
                    val backdrop = if (hasUnderlay) Modifier.underlay() else Modifier
                    Box(Modifier.fillMaxSize().reportCenterOnScreen { centerOnScreen = it }.then(backdrop))
                }
            }
            popup = PopupWindow(content, CONTENT_PX, CONTENT_PX)
        }
    }

    @After
    fun closeThePopup() = dismiss()

    @Test
    fun theNextWindowGetsTheBlurFlag() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
        show()
        awaitSource(UnderlaySource.SystemBlur)
        val firstWindow = compose.runOnUiThread { content.rootView }

        dismiss()
        show()
        awaitSource(UnderlaySource.SystemBlur)

        compose.runOnUiThread { assertNotSame(firstWindow, content.rootView) }
        awaitBlurFlag()
    }

    @Test
    fun theNextWindowGetsASnapshotOfItsOwn() {
        systemBlur.switchOff()
        show()
        awaitBackdropOf(Color.Red)

        dismiss()
        hostColor = Color.Blue
        compose.waitForIdle()
        show()

        awaitBackdropOf(Color.Blue)
    }

    @Test
    fun theNextWindowStillFollowsTheGesture() {
        systemBlur.switchOff()
        showAgainOver(Color.Red)

        progress = 0f

        awaitCenterOf(Color.Red)
    }

    @Test
    fun theNextWindowStillRefreshes() {
        systemBlur.switchOff()
        showAgainOver(Color.Red)
        hostColor = Color.Blue
        compose.waitForIdle()

        compose.runOnUiThread { underlay.refresh() }

        awaitBackdropOf(Color.Blue)
    }

    @Test
    fun theSourceIsNullBetweenTheWindows() {
        show()
        awaitBackdrop()

        dismiss()

        compose.runOnUiThread { assertNull(underlay.source) }
    }

    @Test
    fun anUnderlayComposedWithoutAWindowWaitsForTheNextOne() {
        hasUnderlay = false
        show()
        compose.awaitOrFail({ "the popup was never laid out" }) { centerOnScreen != null }
        dismiss()

        hasUnderlay = true
        compose.waitForIdle()
        compose.runOnUiThread { assertNull(underlay.source, "no window shows the overlay, reported $reported") }

        show()
        awaitBackdrop()
        if (isCrossWindowBlurEnabled()) awaitBlurFlag()
    }

    private fun Modifier.underlay(): Modifier = blurredUnderlay(
        blurRadius = 16.dp,
        tint = TINT,
        fallback = BEHIND_THE_BACKDROP,
        state = underlay,
        progress = { progress },
        onSourceChange = { reported += it },
    )

    private fun show() = compose.runOnUiThread { popup.showAtLocation(compose.activity.window.decorView, Gravity.CENTER, 0, 0) }

    private fun dismiss() = compose.runOnUiThread { popup.dismiss() }

    private fun awaitBackdrop() {
        compose.awaitOrFail({ "no backdrop, the source is ${underlay.source}, reported $reported" }) {
            underlay.source?.isBackdrop() == true
        }
    }

    private fun awaitSource(source: UnderlaySource) {
        compose.awaitOrFail({ "never reached $source, reported $reported" }) { underlay.source == source }
    }

    private fun awaitBlurFlag() {
        compose.awaitOrFail({ "the window has no blur flag, the source is ${underlay.source}" }) {
            compose.runOnUiThread { content.rootView.hasBlurBehind() }
        }
    }

    private fun showAgainOver(host: Color) {
        show()
        awaitBackdropOf(host)
        dismiss()
        show()
        awaitBackdropOf(host)
    }

    private fun awaitBackdropOf(host: Color) = awaitCenterOf(host.tinted(TINT))

    private fun awaitCenterOf(expected: Color) {
        compose.awaitOrFail({ "no $expected at the centre, reported $reported" }) {
            val center = centerOnScreen ?: return@awaitOrFail false
            screenshot().colorAt(center).matches(expected)
        }
    }

    private fun View.hasBlurBehind(): Boolean {
        val params = assertIs<WindowManager.LayoutParams>(layoutParams)

        return params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0
    }

    private companion object {
        const val CONTENT_PX = 240
    }
}
