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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

    private val targetSide = 60.dp.roundToPx()
    private val half = targetSide / 2f
    private val targetLeft = 90.dp.roundToPx()
    private val targetTop = 160.dp.roundToPx()
    private val scrolledBy = 80.dp.roundToPx()
    private val blur = 8.dp.roundToPx().toFloat()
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
            addView(target, FrameLayout.LayoutParams(targetSide, targetSide).apply { setMargins(targetLeft, targetTop, 0, 0) })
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
        assertShows("the edge inside the target", center - Offset(half - EDGE_PX, 0f), TARGET)
        assertShows("the host beside it", center + Offset(targetSide.toFloat(), 0f), HOST.tinted(TINT))
    }

    @Test
    fun theCornersOfARoundedCutoutAreCovered() {
        showTheOverlay(cutoutRadius = half)
        val center = targetCenter()
        val corner = Offset(half - EDGE_PX * 2, half - EDGE_PX * 2)

        assertShows("the target", center, TARGET)
        compose.awaitOrFail({ "the corner stayed sharp" }) { !screenshot().colorAt(center + corner).matches(TARGET) }
    }

    @Test
    fun theCutoutFollowsAScrolledTargetAndItsVisiblePart() {
        showTheOverlay()
        val start = targetCenter()
        assertShows("the target", start, TARGET)

        scrollTo(scrolledBy)
        val scrolled = targetCenter()
        assertEquals(scrolledBy.toFloat(), start.y - scrolled.y)
        assertShows("the target", scrolled, TARGET)
        assertShows("the place it left", start, TARGET.tinted(TINT))

        scrollTo(targetTop + targetSide / 2)
        assertShows("the visible half", targetCenter() + Offset(0f, half / 2), TARGET)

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
            Offset(targetLeft + half, targetTop + half)
        assertShows("the edge inside the scaled target", center - Offset(targetSide - EDGE_PX, 0f), TARGET)
        assertShows("the edge inside the scaled target", center + Offset(targetSide - EDGE_PX, 0f), TARGET)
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
            Offset(left + half / 2, top + half)
        }

        assertShows("the target", center, TARGET)
        assertShows("the edge inside the target", center + Offset(half / 2 - EDGE_PX, 0f), TARGET)
        assertShows("the host beside it", center + Offset(targetSide.toFloat(), 0f), HOST.tinted(TINT))
    }

    @Test
    fun aTargetWithClipBoundsIsCutOutWhereItShows() {
        compose.runOnUiThread { target.clipBounds = Rect(0, 0, targetSide, targetSide / 2) }
        showTheOverlay()
        val center = targetCenter()

        assertShows("the visible half", center - Offset(0f, half / 2), TARGET)
        assertShows("the host in place of the clipped half", center + Offset(0f, half / 2), HOST.tinted(TINT))
    }

    @Test
    fun aRotatedOverlayCutsOutOnlyWhatShowsOfTheTarget() {
        assumeTrue("Android 7.0 does not turn a path clip with its view", Build.VERSION.SDK_INT != Build.VERSION_CODES.N)
        compose.runOnUiThread { target.clipBounds = Rect(0, 0, targetSide, targetSide / 2) }
        showTheOverlay(rotation = 45f)
        val center = targetCenter()

        assertShows("the visible half", center - Offset(0f, half / 2), TARGET)
        assertShows("the host in place of the clipped half", center + Offset(0f, half / 2), HOST.tinted(TINT))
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
        assertShows("the host beside it", center + Offset(targetSide.toFloat(), 0f), HOST.tinted(TINT))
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

    private fun showTheOverlay(
        cutoutRadius: Float = 0f,
        cornerRadius: Float? = null,
        rotation: Float = 0f,
        systemBlurAllowed: Boolean = false,
    ) {
        if (!systemBlurAllowed) systemBlur.switchOff()
        compose.runOnUiThread {
            val overlay = View(compose.activity).apply { this.rotation = rotation }
            underlay = overlay.blurredUnderlay(blur, TINT.toArgb(), Color.Yellow.toArgb()) { reported += it }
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

    private fun Dp.roundToPx(): Int = with(compose.density) { roundToPx() }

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
        const val CONTENT_PX = 6000
        const val CORNER_PX = 80f
        const val EDGE_PX = 3f
        const val SETTLE_MILLIS = 500L
    }
}
