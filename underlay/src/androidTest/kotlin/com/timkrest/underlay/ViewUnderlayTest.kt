// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.PopupWindow
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.view.doOnAttach
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ViewUnderlayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private var dismiss: () -> Unit = {}
    private lateinit var underlay: ViewUnderlay

    @After
    fun closeTheOverlay() {
        compose.runOnUiThread { dismiss() }
    }

    @Test
    fun aViewDialogNeverReportsTheFallback() {
        showInDialog()

        awaitBackdrop()
        assertFalse(UnderlaySource.Fallback in reported)
    }

    @Test
    fun aPopupWindowNeverReportsTheFallback() {
        showInPopupWindow()

        awaitBackdrop()
        assertFalse(UnderlaySource.Fallback in reported)
    }

    @Test
    fun withoutSystemBlurAViewDialogDrawsTheHost() {
        systemBlur.switchOff()

        val content = showInDialog()

        awaitBackdropOf(HOST, content)
    }

    @Test
    fun aViewOnASoftwareLayerDrawsTheHost() {
        systemBlur.switchOff()

        val content = showInDialog(configureContent = { view ->
            view.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        })

        awaitBackdropOf(HOST, content)
    }

    @Test
    fun aSecureHostStaysOutOfAnInsecureOverlay() {
        systemBlur.switchOff()
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }

        showInDialog()

        compose.awaitOrFail({ "the secure host was not refused, reported $reported" }) {
            reported.lastOrNull() == UnderlaySource.Fallback
        }
        assertFalse(UnderlaySource.Snapshot in reported)
    }

    @Test
    fun aHostTurningSecureDropsTheSnapshot() {
        systemBlur.switchOff()
        showInDialog()
        compose.awaitOrFail({ "no snapshot to take away, reported $reported" }) {
            reported.lastOrNull() == UnderlaySource.Snapshot
        }

        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }

        compose.awaitOrFail({ "the snapshot outlived FLAG_SECURE, reported $reported" }) {
            reported.lastOrNull() == UnderlaySource.Fallback
        }
    }

    @Test
    fun aSecureHostUnderASecureOverlayReachesTheSnapshot() {
        systemBlur.switchOff()
        secureTheHost()

        showInDialog(configureWindow = { it.addFlags(WindowManager.LayoutParams.FLAG_SECURE) })

        awaitSource(UnderlaySource.Snapshot)
        assertFalse(UnderlaySource.Fallback in reported, "the secure overlay was refused, reported $reported")
    }

    @Test
    fun aHostNoLongerSecureGetsItsSnapshotBack() {
        systemBlur.switchOff()
        val content = showInDialog()
        awaitSource(UnderlaySource.Snapshot)
        secureTheHost()
        awaitSource(UnderlaySource.Fallback)

        paintTheHostWindow(OTHER_HOST)
        openUpTheHost()

        awaitBackdropOf(OTHER_HOST, content)
    }

    @Test
    fun aHostSecureOnlyInTheBackgroundGetsItsSnapshotBack() {
        systemBlur.switchOff()
        val content = showInDialog()
        awaitSource(UnderlaySource.Snapshot)

        secureTheHost()
        whileInTheBackground { }
        openUpTheHost()

        awaitBackdropOf(HOST, content)
    }

    @Test
    fun aRefreshInTheBackgroundLandsOnReturn() {
        systemBlur.switchOff()
        val content = showInDialog()
        awaitBackdropOf(HOST, content)

        whileInTheBackground {
            paintTheHostWindow(OTHER_HOST)
            compose.runOnUiThread { underlay.refresh() }
        }

        awaitBackdropOf(OTHER_HOST, content)
        assertFalse(UnderlaySource.Fallback in reported, "the refresh gave up in the background, reported $reported")
    }

    @Test
    fun aDialogShownInTheBackgroundHasItsBackdropOnReturn() {
        assumeTrue(
            "Android 8 and 9 leave the window of a dialog shown in the background 0 px large",
            Build.VERSION.SDK_INT !in Build.VERSION_CODES.O..Build.VERSION_CODES.P,
        )
        systemBlur.switchOff()
        lateinit var content: View
        showHost()

        whileInTheBackground { content = showDialog() }

        awaitBackdropOf(HOST, content)
        assertFalse(UnderlaySource.Fallback in reported, "the capture gave up in the background, reported $reported")
    }

    @Test
    fun systemBlurStoppingInTheBackgroundLeavesASnapshotOnReturn() {
        assumeTrue("the emulator has no cross-window blur", isCrossWindowBlurEnabled())
        val content = showInDialog()
        awaitSource(UnderlaySource.SystemBlur)

        whileInTheBackground { systemBlur.switchOff() }

        awaitBackdropOf(HOST, content)
        assertFalse(UnderlaySource.Fallback in reported, "the capture gave up in the background, reported $reported")
    }

    @Test
    fun aRefreshOnEveryFrameKeepsUpWithTheHost() {
        systemBlur.switchOff()
        val content = showInDialog()
        awaitBackdropOf(HOST, content)

        compose.onEveryFrame({ underlay.refresh() }) {
            paintTheHostWindow(OTHER_HOST)
            awaitBackdropOf(OTHER_HOST, content)
        }
    }

    @Test
    fun goingLiveOverAStillHostShowsItAsItIsNow() {
        systemBlur.switchOff()
        val content = showInDialog()
        awaitBackdropOf(HOST, content)
        paintTheHostWindow(OTHER_HOST)
        compose.waitForIdle()
        SystemClock.sleep(SETTLE_MILLIS)

        compose.runOnUiThread { underlay.liveSnapshot = true }

        awaitBackdropOf(OTHER_HOST, content)
    }

    @Test
    fun aNewTintShowsOverTheSameSnapshot() {
        systemBlur.switchOff()
        val content = showInDialog()
        compose.awaitOrFail({ "no snapshot to tint, reported $reported" }) {
            reported.lastOrNull() == UnderlaySource.Snapshot
        }

        compose.runOnUiThread { underlay.tint = OTHER_TINT.toArgb() }

        compose.awaitOrFail({ "the new tint never showed" }) {
            screenshot().colorAt(content.centerOnScreen()).matches(HOST.tinted(OTHER_TINT))
        }
    }

    @Test
    fun theUnderlayFillsTheBoundsItsBackgroundIsGiven() {
        val fallback = Color.Red.toArgb()
        val drawn = compose.runOnUiThread {
            val view = View(compose.activity)
            view.blurredUnderlay(blurRadius = 0f, tint = Color.Transparent.toArgb(), fallback = fallback)
            createBitmap(4, 4).also {
                view.background.setBounds(2, 2, 4, 4)
                view.background.draw(Canvas(it))
            }
        }

        assertEquals(Color.Transparent.toArgb(), drawn[1, 1])
        assertEquals(fallback, drawn[3, 3])
    }

    @Test
    fun theUnderlayKeepsTheOldBackgroundSize() {
        val view = compose.runOnUiThread {
            View(compose.activity).apply {
                background = GradientDrawable().apply { setSize(MINIMUM_WIDTH_PX, MINIMUM_HEIGHT_PX) }
                installUnderlay(this)
                measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            }
        }

        assertEquals(MINIMUM_WIDTH_PX, view.measuredWidth)
        assertEquals(MINIMUM_HEIGHT_PX, view.measuredHeight)
    }

    @Test
    fun removingRestoresTheWindowBlur() {
        assumeTrue("the emulator has no cross-window blur", isCrossWindowBlurEnabled())
        var window: Window? = null
        showInDialog(configureWindow = { dialogWindow ->
            window = dialogWindow
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                dialogWindow.attributes = dialogWindow.attributes.apply { blurBehindRadius = OWN_BLUR_RADIUS_PX }
            }
        })
        compose.awaitOrFail({ "no system blur to remove, reported $reported" }) {
            reported.lastOrNull() == UnderlaySource.SystemBlur
        }

        compose.runOnUiThread { underlay.remove() }

        val attributes = compose.runOnUiThread { checkNotNull(window).attributes }
        assertTrue(attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0, "the window lost its own blur")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) assertEquals(OWN_BLUR_RADIUS_PX, attributes.blurBehindRadius)
    }

    @Test
    fun aReattachedViewGetsItsBackdropBack() {
        val content = showInDialog()
        awaitBackdrop()
        val parent = content.parent as ViewGroup

        compose.runOnUiThread { parent.removeView(content) }
        compose.runOnUiThread { assertNull(underlay.source) }
        reported.clear()
        compose.runOnUiThread { parent.addView(content, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }

        awaitBackdrop()
    }

    @Test
    fun aSecondCallReplacesTheUnderlay() {
        val previous = ColorDrawable(Color.Blue.toArgb())
        val content = showInDialog(background = previous)
        awaitBackdrop()
        val first = underlay
        reported.clear()

        compose.runOnUiThread { installUnderlay(content) }
        awaitBackdrop()
        compose.runOnUiThread { underlay.remove() }

        assertNull(first.source)
        assertNull(underlay.source)
        assertSame(previous, content.background)
    }

    @Test
    fun anAttachedViewHasItsSourceByTheFirstFrame() {
        val content = showInDialog()
        awaitBackdrop()
        reported.clear()
        val drawnWith = CopyOnWriteArrayList<String>()

        compose.runOnUiThread {
            installUnderlay(content)
            content.viewTreeObserver.addOnDrawListener { drawnWith += "${underlay.source}" }
        }
        compose.awaitOrFail({ "the new underlay was never drawn, reported $reported" }) { drawnWith.isNotEmpty() }

        assertFalse("null" in drawnWith, "an unbound underlay drew the fallback: $drawnWith")
    }

    @Test
    fun removingDuringTheFirstCaptureStopsReports() {
        systemBlur.switchOff()
        val previous = ColorDrawable(Color.Blue.toArgb())
        val content = showInDialog(background = previous, configureContent = { view -> view.doOnAttach { underlay.remove() } })

        compose.awaitOrFail({ "the underlay was never removed" }) { compose.runOnUiThread { content.background === previous } }
        SystemClock.sleep(SETTLE_MILLIS)

        assertEquals(listOf(UnderlaySource.Pending), reported, "the capture outlived remove()")
        assertNull(underlay.source)
    }

    @Test
    fun anotherBackgroundTakesTheUnderlayOff() {
        val content = showInDialog()
        awaitBackdrop()

        compose.runOnUiThread { content.background = ColorDrawable(Color.Blue.toArgb()) }

        compose.awaitOrFail({ "the underlay kept running under another background" }) {
            compose.runOnUiThread { underlay.source } == null
        }
    }

    @Test
    fun aRoundedViewDialogUsesTheSnapshot() {
        assumeTrue("the emulator has no cross-window blur", isCrossWindowBlurEnabled())
        var window: Window? = null
        var previous: Drawable? = null
        showInDialog(
            theme = android.R.style.Theme_Material_Panel,
            configureWindow = { dialogWindow ->
                window = dialogWindow
                previous = dialogWindow.decorView.background
            },
            configureContent = { underlay.cornerRadius = CORNER_PX },
        )

        compose.awaitOrFail({ "no snapshot under the rounded view, reported $reported" }) {
            reported.lastOrNull() == UnderlaySource.Snapshot
        }

        assertFalse(UnderlaySource.SystemBlur in reported, "a View dialog's window is out of reach")
        compose.runOnUiThread {
            val attached = checkNotNull(window)
            assertSame(previous, attached.decorView.background)
            assertEquals(0, attached.attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
    }

    @Test
    fun aRoundedViewDialogWithItsWindowBlursUnderTheWindow() {
        assumeTrue("the emulator has no cross-window blur", isCrossWindowBlurEnabled())
        var window: Window? = null
        showInDialog(
            theme = android.R.style.Theme_Material_Panel,
            configureWindow = { dialogWindow ->
                window = dialogWindow
                underlay.overlayWindow = dialogWindow
            },
            configureContent = { underlay.cornerRadius = CORNER_PX },
        )

        compose.awaitOrFail({ "no system blur under the rounded view, reported $reported" }) {
            reported.lastOrNull() == UnderlaySource.SystemBlur
        }

        compose.runOnUiThread {
            val attached = checkNotNull(window)
            val background = attached.decorView.background
            assertTrue(background is GradientDrawable, "the window background is $background")
            assertEquals(CORNER_PX, background.cornerRadius)
            assertEquals(0, attached.attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
    }

    private fun awaitBackdrop() {
        compose.awaitOrFail({ "no backdrop under the view, reported $reported" }) {
            reported.lastOrNull()?.isBackdrop() == true
        }
        compose.runOnUiThread { assertSame(reported.last(), underlay.source) }
    }

    private fun showInDialog(
        background: ColorDrawable? = null,
        theme: Int = 0,
        configureWindow: (Window) -> Unit = {},
        configureContent: (View) -> Unit = {},
    ): View {
        showHost()
        return showDialog(background, theme, configureWindow, configureContent)
    }

    private fun showDialog(
        background: ColorDrawable? = null,
        theme: Int = 0,
        configureWindow: (Window) -> Unit = {},
        configureContent: (View) -> Unit = {},
    ): View = compose.runOnUiThread {
        val content = View(compose.activity).apply { this.background = background }
        installUnderlay(content)
        configureContent(content)
        val frame = FrameLayout(compose.activity).apply {
            setBackgroundColor(BEHIND_THE_BACKDROP.toArgb())
            addView(content, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val dialog = Dialog(compose.activity, theme).apply {
            setContentView(frame, ViewGroup.LayoutParams(CONTENT_PX, CONTENT_PX))
            window?.setDimAmount(0f)
            window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            window?.let(configureWindow)
            show()
        }
        dismiss = dialog::dismiss
        content
    }

    private fun showInPopupWindow(): View {
        showHost()
        return compose.runOnUiThread {
            val content = FrameLayout(compose.activity)
            installUnderlay(content)
            val popup = PopupWindow(content, CONTENT_PX, CONTENT_PX)
            popup.showAtLocation(compose.activity.window.decorView, Gravity.CENTER, 0, 0)
            dismiss = popup::dismiss
            content
        }
    }

    private fun installUnderlay(view: View) {
        underlay = view.blurredUnderlay(
            blurRadius = BLUR_PX,
            tint = TINT.toArgb(),
            fallback = FALLBACK.toArgb(),
            onSourceChange = { reported += it },
        )
    }

    private fun showHost() {
        compose.setContent { Box(Modifier.fillMaxSize()) }
        paintTheHostWindow(HOST)
        compose.waitForIdle()
    }

    private fun paintTheHostWindow(color: Color) = compose.paintTheHostWindow(color)

    private fun secureTheHost() = compose.runOnUiThread {
        compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun openUpTheHost() = compose.runOnUiThread {
        compose.activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun whileInTheBackground(action: () -> Unit) = compose.whileInTheBackground(action)

    private fun awaitSource(source: UnderlaySource) {
        compose.awaitOrFail({ "no $source, reported $reported" }) { reported.lastOrNull() == source }
    }

    private fun awaitBackdropOf(host: Color, content: View) {
        var shown: Color? = null
        compose.awaitOrFail({ "no $host host behind ${content.width}x${content.height} px, it shows $shown, reported $reported" }) {
            if (reported.lastOrNull() == UnderlaySource.Snapshot) shown = screenshot().colorAt(content.centerOnScreen())
            shown?.matches(host.tinted(TINT)) == true
        }
    }

    private fun View.centerOnScreen(): Offset {
        val location = IntArray(2)
        compose.runOnUiThread { getLocationOnScreen(location) }

        return Offset(location[0] + CONTENT_PX / 2f, location[1] + CONTENT_PX / 2f)
    }

    private companion object {
        val HOST = Color.Red
        val OTHER_HOST = Color.Blue
        val FALLBACK = Color.Yellow
        val OTHER_TINT = Color.Blue.copy(alpha = 0.5f)
        const val CONTENT_PX = 240
        const val MINIMUM_WIDTH_PX = 120
        const val MINIMUM_HEIGHT_PX = 80
        const val OWN_BLUR_RADIUS_PX = 19
        const val SETTLE_MILLIS = 500L
        const val CORNER_PX = 32f
        const val BLUR_PX = 16f
    }
}
