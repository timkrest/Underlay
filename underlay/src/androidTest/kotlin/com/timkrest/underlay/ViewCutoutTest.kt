// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@RunWith(AndroidJUnit4::class)
class ViewCutoutTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private lateinit var scroll: ScrollView
    private lateinit var content: FrameLayout
    private lateinit var target: View
    private lateinit var underlay: ViewUnderlay
    private var dialog: Dialog? = null

    @Before
    fun showTheHost() = compose.runOnUiThread {
        val activity = compose.activity
        target = View(activity).apply { setBackgroundColor(TARGET.toArgb()) }
        content = FrameLayout(activity).apply {
            addView(target, FrameLayout.LayoutParams(TARGET_PX, TARGET_PX).apply { setMargins(TARGET_LEFT_PX, TARGET_TOP_PX, 0, 0) })
            addView(View(activity), FrameLayout.LayoutParams(1, CONTENT_PX))
        }
        scroll = ScrollView(activity).apply {
            setBackgroundColor(HOST.toArgb())
            isVerticalScrollBarEnabled = false
            addView(content)
        }
        activity.setContentView(scroll)
    }

    @After
    fun closeTheOverlay() {
        compose.runOnUiThread { dialog?.dismiss() }
    }

    @Test
    fun theTargetStaysSharp() {
        showTheOverlay()
        val center = targetCenter()

        assertShows("the target", center, TARGET)
        assertShows("the edge inside the target", center - Offset(HALF_PX - EDGE_PX, 0f), TARGET)
        assertShows("the host beside it", center + Offset(TARGET_PX.toFloat(), 0f), HOST.tinted(TINT))
    }

    @Test
    fun theCornersOfARoundedCutoutAreCovered() {
        showTheOverlay(cutoutRadius = HALF_PX)
        val center = targetCenter()
        val corner = Offset(HALF_PX - EDGE_PX * 2, HALF_PX - EDGE_PX * 2)

        assertShows("the target", center, TARGET)
        compose.awaitOrFail({ "the corner stayed sharp" }) { !screenshot().colorAt(center + corner).matches(TARGET) }
    }

    @Test
    fun theCutoutFollowsAScrolledTargetAndItsVisiblePart() {
        showTheOverlay()
        val start = targetCenter()
        assertShows("the target", start, TARGET)

        scrollTo(SCROLL_PX)
        val scrolled = targetCenter()
        assertEquals(SCROLL_PX.toFloat(), start.y - scrolled.y)
        assertShows("the target", scrolled, TARGET)
        assertShows("the place it left", start, TARGET.tinted(TINT))

        scrollTo(TARGET_TOP_PX + TARGET_PX / 2)
        assertShows("the visible half", targetCenter() + Offset(0f, HALF_PX / 2), TARGET)

        scrollTo(CONTENT_PX)
        assertShows("the place it left", start, TARGET.tinted(TINT))
        assertShows("the place scrolled through", scrolled, HOST.tinted(TINT))
    }

    @Test
    fun aScaledTargetIsCutOutAsItIsDrawn() {
        showTheOverlay()

        compose.runOnUiThread {
            target.scaleX = 2f
            target.scaleY = 2f
        }

        val center = compose.runOnUiThread { scroll.topLeft() } +
            Offset(TARGET_LEFT_PX + HALF_PX, TARGET_TOP_PX + HALF_PX)
        assertShows("the edge inside the scaled target", center - Offset(TARGET_PX - EDGE_PX, 0f), TARGET)
        assertShows("the edge inside the scaled target", center + Offset(TARGET_PX - EDGE_PX, 0f), TARGET)
    }

    @Test
    fun aTargetInAScaledHostWindowIsCutOutAsItIsDrawn() {
        compose.runOnUiThread {
            compose.activity.window.decorView.run {
                pivotX = 0f
                scaleX = 0.5f
            }
        }
        showTheOverlay()
        val center = compose.runOnUiThread {
            val (left, top) = IntArray(2).also(target::getLocationOnScreen)
            Offset(left + HALF_PX / 2, top + HALF_PX)
        }

        assertShows("the target", center, TARGET)
        assertShows("the edge inside the target", center + Offset(HALF_PX / 2 - EDGE_PX, 0f), TARGET)
        assertShows("the host beside it", center + Offset(TARGET_PX.toFloat(), 0f), HOST.tinted(TINT))
    }

    @Test
    fun aTargetWithClipBoundsIsCutOutWhereItShows() {
        compose.runOnUiThread { target.clipBounds = Rect(0, 0, TARGET_PX, TARGET_PX / 2) }
        showTheOverlay()
        val center = targetCenter()

        assertShows("the visible half", center - Offset(0f, HALF_PX / 2), TARGET)
        assertShows("the host in place of the clipped half", center + Offset(0f, HALF_PX / 2), HOST.tinted(TINT))
    }

    @Test
    fun aHiddenOrRemovedTargetLeavesNoCutout() {
        showTheOverlay()
        val center = targetCenter()
        assertShows("the target", center, TARGET)

        compose.runOnUiThread { target.visibility = View.INVISIBLE }
        assertShows("the hidden target", center, TARGET.tinted(TINT))

        compose.runOnUiThread { target.visibility = View.VISIBLE }
        assertShows("the target", center, TARGET)

        compose.runOnUiThread { content.removeView(target) }
        assertShows("the removed target", center, TARGET.tinted(TINT))
    }

    @Test
    fun theCutoutIsRemovedAtRuntime() {
        showTheOverlay()
        val center = targetCenter()
        assertShows("the target", center, TARGET)

        compose.runOnUiThread { underlay.setCutout(null) }

        assertShows("the covered target", center, TARGET.tinted(TINT))
    }

    @Test
    fun theCutoutCombinesWithTheCornerRadius() {
        showTheOverlay(cornerRadius = CORNER_PX)
        val center = targetCenter()
        val corner = compose.runOnUiThread { scroll.topLeft() } + Offset(EDGE_PX, EDGE_PX)

        assertShows("the target", center, TARGET)
        assertShows("the host beside it", center + Offset(TARGET_PX.toFloat(), 0f), HOST.tinted(TINT))
        assertShows("the corner outside the underlay", corner, HOST)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.S)
    fun theCutoutTradesTheSystemBlurForASnapshot() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
        showTheOverlay(systemBlurAllowed = true)
        awaitSource(UnderlaySource.Snapshot)

        compose.runOnUiThread { underlay.setCutout(null) }
        awaitSource(UnderlaySource.SystemBlur)

        compose.runOnUiThread { underlay.setCutout(target) }
        awaitSource(UnderlaySource.Snapshot)
        assertShows("the target", targetCenter(), TARGET)
    }

    @Test
    fun aRadiusThatIsNoRadiusIsRefused() {
        showTheOverlay()

        compose.runOnUiThread {
            listOf(-1f, Float.NaN, Float.POSITIVE_INFINITY).forEach { radius ->
                assertFailsWith<IllegalArgumentException> { underlay.setCutout(target, radius) }
            }
        }
    }

    private fun showTheOverlay(cutoutRadius: Float = 0f, cornerRadius: Float? = null, systemBlurAllowed: Boolean = false) {
        if (!systemBlurAllowed) systemBlur.switchOff()
        compose.runOnUiThread {
            val overlay = View(compose.activity)
            underlay = overlay.blurredUnderlay(BLUR_PX, TINT.toArgb(), Color.Yellow.toArgb()) { reported += it }
            underlay.cornerRadius = cornerRadius
            underlay.setCutout(target, cutoutRadius)
            dialog = Dialog(compose.activity).apply {
                setContentView(overlay)
                checkNotNull(window).run {
                    setDimAmount(0f)
                    setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                    setLayout(MATCH_PARENT, MATCH_PARENT)
                }
                show()
            }
        }
        awaitSource(UnderlaySource.Snapshot)
        SystemClock.sleep(SETTLE_MILLIS)
    }

    private fun scrollTo(y: Int) = compose.runOnUiThread { scroll.scrollTo(0, y) }

    private fun targetCenter(): Offset = compose.runOnUiThread { target.centerOnScreen() }

    private fun View.topLeft(): Offset = centerOnScreen() - Offset(width / 2f, height / 2f)

    private fun awaitSource(source: UnderlaySource) {
        compose.awaitOrFail({ "no $source, reported $reported" }) { reported.lastOrNull() == source }
    }

    private fun assertShows(name: String, point: Offset, expected: Color) {
        var shown: Color? = null
        compose.awaitOrFail({ "expected $expected at $name, the screen shows $shown at $point" }) {
            shown = screenshot().colorAt(point)
            shown?.matches(expected) == true
        }
    }

    private companion object {
        val HOST = Color.Red
        val TARGET = Color.Blue
        const val BLUR_PX = 24f
        const val TARGET_PX = 200
        const val HALF_PX = TARGET_PX / 2f
        const val TARGET_LEFT_PX = 300
        const val TARGET_TOP_PX = 800
        const val CONTENT_PX = 6000
        const val SCROLL_PX = 400
        const val CORNER_PX = 80f
        const val EDGE_PX = 3f
        const val SETTLE_MILLIS = 500L
    }
}
