// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ShapeDrawable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

@RunWith(AndroidJUnit4::class)
class ReplacedBackgroundTest {

    @get:Rule
    val scenario = ActivityScenarioRule(ComponentActivity::class.java)

    private data class Padding(val left: Int, val top: Int, val right: Int, val bottom: Int)

    @Test
    fun explicitPaddingSurvivesTheUnderlayAndItsRemoval() = onActivity { activity ->
        val view = View(activity).apply {
            background = paddedBackground()
            setPadding(1, 2, 3, 4)
        }

        view.assertPaddingSurvives(Padding(1, 2, 3, 4))
    }

    @Test
    fun relativePaddingSurvivesAndStillFollowsTheLayoutDirection() = onActivity { activity ->
        val view = View(activity).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = paddedBackground()
            setPaddingRelative(1, 2, 3, 4)
        }

        view.assertPaddingSurvives(Padding(3, 2, 1, 4))

        view.layoutDirection = View.LAYOUT_DIRECTION_LTR
        assertEquals(Padding(1, 2, 3, 4), view.padding())
    }

    @Test
    fun theOldBackgroundsPaddingSurvivesAttachingAndALayoutDirectionChange() = onActivity { activity ->
        val view = View(activity).apply { background = paddedBackground() }
        val untouched = View(activity).apply { background = paddedBackground() }
        val underlay = view.installUnderlay()
        val parent = FrameLayout(activity).apply {
            addView(view)
            addView(untouched)
        }
        activity.setContentView(parent)

        assertEquals(BACKGROUND_PADDING, view.padding())

        view.layoutDirection = View.LAYOUT_DIRECTION_RTL
        untouched.layoutDirection = View.LAYOUT_DIRECTION_RTL
        assertEquals(untouched.padding(), view.padding(), "the underlay changed what the background's padding resolves to")

        underlay.remove()
        assertEquals(untouched.padding(), view.padding(), "remove() moved the content")
    }

    @Test
    fun paddingBesideAnInsetScrollbarSurvives() = onActivity { activity ->
        val view = ScrollView(activity).apply {
            scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
            background = paddedBackground()
            setPadding(0, 0, 0, 0)
        }
        assertNotEquals(0, view.paddingRight, "the scrollbar takes no space")
        view.setPadding(1, 2, 3, 4)

        view.assertPaddingSurvives(view.padding())
    }

    @Test
    fun paddingSetUnderTheUnderlaySurvivesItsRemoval() = onActivity { activity ->
        val view = View(activity).apply { background = paddedBackground() }
        val underlay = view.installUnderlay()

        view.setPadding(5, 6, 7, 8)
        underlay.remove()

        assertEquals(Padding(5, 6, 7, 8), view.padding())
    }

    @Test
    fun aSecondUnderlayKeepsThePadding() = onActivity { activity ->
        val view = View(activity).apply {
            background = paddedBackground()
            setPadding(1, 2, 3, 4)
        }

        view.installUnderlay()
        view.installUnderlay()

        assertEquals(Padding(1, 2, 3, 4), view.padding())
    }

    @Test
    fun anUnderlayWithoutAnOldBackgroundKeepsThePadding() = onActivity { activity ->
        val view = View(activity).apply { setPadding(1, 2, 3, 4) }

        view.assertPaddingSurvives(Padding(1, 2, 3, 4))
    }

    @Test
    fun aBackgroundSetBeforeTheFirstFrameKeepsTheUnderlayFromStarting() {
        val reported = CopyOnWriteArrayList<UnderlaySource>()
        onActivity { activity ->
            val view = View(activity)
            activity.setContentView(view)
            view.blurredUnderlay(blurRadius = 16f, tint = Color.GREEN, fallback = Color.YELLOW) { reported += it }
            view.background = paddedBackground()
        }

        SystemClock.sleep(A_FEW_FRAMES_MILLIS)

        assertEquals(emptyList(), reported.toList())
    }

    @Test
    @SdkSuppress(minSdkVersion = 24)
    fun theOutlineSurvivesTheUnderlayAndItsRemoval() = onActivity { activity ->
        val view = View(activity).apply {
            background = GradientDrawable().apply {
                setColor(Color.RED)
                cornerRadius = CORNER_PX
            }
            layout(0, 0, WIDTH_PX, HEIGHT_PX)
        }

        val underlay = view.installUnderlay()
        view.assertRoundedOutline()

        underlay.remove()
        view.assertRoundedOutline()
    }

    private fun View.assertPaddingSurvives(expected: Padding) {
        val previous = background
        assertEquals(expected, padding(), "before the underlay")

        val underlay = installUnderlay()
        assertEquals(expected, padding(), "under the underlay")

        val parent = FrameLayout(context).apply {
            addView(this@assertPaddingSurvives, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        }
        assertEquals(expected, padding(), "after a measure")

        underlay.remove()
        assertSame(previous, background)
        assertEquals(expected, padding(), "after remove()")

        parent.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        assertEquals(expected, padding(), "after remove() and a measure")
    }

    @SdkSuppress(minSdkVersion = 24)
    private fun View.assertRoundedOutline() {
        draw(android.graphics.Canvas(createBitmap(WIDTH_PX, HEIGHT_PX)))
        val outline = Outline().also { outlineProvider.getOutline(this, it) }
        val rect = Rect().also(outline::getRect)

        assertEquals(CORNER_PX, outline.radius)
        assertEquals(Rect(0, 0, WIDTH_PX, HEIGHT_PX), rect)
    }

    private fun View.installUnderlay(): ViewUnderlay = blurredUnderlay(blurRadius = 16f, tint = Color.GREEN, fallback = Color.YELLOW)

    private fun View.padding() = Padding(paddingLeft, paddingTop, paddingRight, paddingBottom)

    private fun paddedBackground(): Drawable = ShapeDrawable().apply {
        BACKGROUND_PADDING.let { setPadding(it.left, it.top, it.right, it.bottom) }
    }

    private fun onActivity(test: (ComponentActivity) -> Unit) {
        scenario.scenario.onActivity(test)
    }

    private companion object {
        const val A_FEW_FRAMES_MILLIS = 500L
        val BACKGROUND_PADDING = Padding(10, 20, 30, 40)
        const val WIDTH_PX = 120
        const val HEIGHT_PX = 80
        const val CORNER_PX = 16f
    }
}
