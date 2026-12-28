// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.os.Build
import android.os.SystemClock
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class ComposeCutoutTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private val draws = AtomicInteger()
    private var targetCutout by mutableStateOf(UnderlayCutout())
    private var overlayCutout by mutableStateOf<UnderlayCutout?>(targetCutout)
    private var targetOffset by mutableStateOf(IntOffset.Zero)
    private var isTargetComposed by mutableStateOf(true)
    private var isTargetMarked by mutableStateOf(true)
    private var isTargetPlaced by mutableStateOf(true)
    private var progress by mutableFloatStateOf(1f)
    private val step get() = with(compose.density) { STEP.roundToPx() }

    @Volatile
    private var target = Rect.Zero

    @Test
    fun theTargetStaysSharpOverASnapshot() = assertTheTargetStaysSharp(liveSnapshot = false)

    @Test
    fun theTargetStaysSharpOverALiveSnapshot() = assertTheTargetStaysSharp(liveSnapshot = true)

    @Test
    fun theTargetStaysSharpOverTheFallback() {
        compose.setContent {
            HostWithTarget()
            Box(Modifier.fillMaxSize().underlay())
        }
        awaitSource(UnderlaySource.Fallback)

        assertShows("the target" to { target.center }, TARGET)
        assertShows("the host beside it" to { target.beside() }, FALLBACK)
    }

    @Test
    fun theTargetStaysSharpHalfwayThroughAGesture() {
        showDialogOverHost()
        progress = 0.5f

        assertShows("the host beside it" to { target.beside() }, HOST.tinted(TINT.copy(alpha = TINT.alpha / 2)))
        assertShows("the target" to { target.center }, TARGET)
    }

    @Test
    fun theCutoutFollowsATargetThatMovesOnce() {
        showDialogOverHost()
        assertShows("the target" to { target.center }, TARGET)
        val left = target
        settle()
        val drawn = draws.get()

        targetOffset = IntOffset(0, step)

        assertShows("the target" to { left.center + Offset(0f, step.toFloat()) }, TARGET)
        assertShows("the place it left" to { left.center }, TARGET.tinted(TINT))
        settle()
        assertEquals(drawn + 1, draws.get(), "one new position took another number of redraws")
    }

    @Test
    fun theCutoutFollowsAScrollingTargetUnderALiveSnapshot() {
        showDialogOverHost(liveSnapshot = true)
        val left = target

        repeat(MOVES) { move -> compose.runOnIdle { targetOffset = IntOffset(0, step * (move + 1) / MOVES) } }

        assertShows("the target" to { left.center + Offset(0f, step.toFloat()) }, TARGET)
        assertShows("the place it left" to { left.center }, HOST.tinted(TINT))
    }

    @Test
    fun aStillHostLeavesTheOverlayQuiet() {
        showDialogOverHost()
        settle()
        val drawn = draws.get()

        settle()

        assertEquals(drawn, draws.get(), "a cutout over a still host kept drawing")
    }

    @Test
    fun aHalfClippedTargetIsCutOutByHalf() {
        val half = with(compose.density) { (TARGET_SIZE / 2).roundToPx() }
        showDialogOverHost {
            Box(Modifier.size(TARGET_SIZE).clipToBounds()) { Target(Modifier.offset { IntOffset(0, half) }) }
        }

        assertShows("the visible half" to { target.center - Offset(0f, half / 2f) }, TARGET)
        assertShows("the clipped half" to { target.center + Offset(0f, half / 2f) }, HOST.tinted(TINT))
    }

    @Test
    fun aTargetThatLeavesTheCompositionLeavesNoCutout() {
        showDialogOverHost()
        assertShows("the target" to { target.center }, TARGET)

        isTargetComposed = false

        assertShows("the place it left" to { target.center }, TARGET.tinted(TINT))
    }

    @Test
    fun aTargetThatDropsTheModifierLeavesNoCutout() {
        showDialogOverHost()
        assertShows("the target" to { target.center }, TARGET)

        isTargetMarked = false
        assertShows("the covered target" to { target.center }, TARGET.tinted(TINT))

        isTargetMarked = true
        assertShows("the target" to { target.center }, TARGET)
    }

    @Test
    fun aTargetComposedButNotPlacedLeavesNoCutout() {
        showDialogOverHost()
        assertShows("the target" to { target.center }, TARGET)

        isTargetPlaced = false
        assertShows("the place it left" to { target.center }, TARGET.tinted(TINT))

        isTargetPlaced = true
        assertShows("the target" to { target.center }, TARGET)
    }

    @Test
    fun aRecycledListItemTakesItsCutoutAlong() {
        val list = LazyListState()
        showDialogOverHost {
            LazyColumn(Modifier.fillMaxSize(), list) {
                items(LIST_ITEMS) { index ->
                    Box(Modifier.fillMaxWidth().height(TARGET_SIZE * 2), Alignment.Center) { if (index == 0) Target() }
                }
            }
        }
        assertShows("the target" to { target.center }, TARGET)
        val shown = target

        compose.runOnIdle { runBlocking { list.scrollToItem(LIST_ITEMS / 2) } }
        assertShows("the place it left" to { shown.center }, TARGET.tinted(TINT))

        compose.runOnIdle { runBlocking { list.scrollToItem(0) } }
        assertShows("the target" to { shown.center }, TARGET)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.S)
    fun theCutoutTradesTheSystemBlurForASnapshot() {
        assumeTrue("cross-window blur is off on this device", isCrossWindowBlurEnabled())
        overlayCutout = null
        showDialog(liveSnapshot = false) { HostWithTarget() }
        awaitSource(UnderlaySource.SystemBlur)

        overlayCutout = targetCutout
        awaitSource(UnderlaySource.Snapshot)
        assertShows("the target" to { target.center }, TARGET)

        isTargetComposed = false
        assertShows("the place it left" to { target.center }, TARGET.tinted(TINT))
        assertEquals(UnderlaySource.Snapshot, reported.last(), "a target off the screen flipped the source")

        overlayCutout = null
        awaitSource(UnderlaySource.SystemBlur)
    }

    @Test
    fun theCutoutIsTakenOutOfTheUnderlayShape() {
        showDialogOverHost(shape = CircleShape)

        assertShows("the target" to { target.center }, TARGET)
        assertShows("the underlay around it" to { target.beside() }, HOST.tinted(TINT))
        assertShows("the corner outside the circle" to { screenshot().run { Offset(width / 40f, width / 5f) } }, HOST)
    }

    @Test
    fun theCutoutShapeFollowsTheDirectionOfTheTarget() {
        targetCutout = UnderlayCutout(START_HALF)
        overlayCutout = targetCutout
        showDialogOverHost {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Target() }
        }

        assertShows("the start half" to { target.center + Offset(target.width / 4, 0f) }, TARGET)
        assertShows("the blurred end half" to { target.center - Offset(target.width / 4, 0f) }, TARGET.tinted(TINT))
    }

    @Test
    fun aRingIsCutOutAsARing() {
        targetCutout = UnderlayCutout(RING)
        overlayCutout = targetCutout
        showDialogOverHost()

        assertShows("the ring" to { target.centerLeft + Offset(target.width / 8, 0f) }, TARGET)
        assertShows("the middle of the ring" to { target.center }, TARGET.tinted(TINT))
    }

    @Test
    fun theCutoutFollowsAShapeThatReadsState() {
        var isWhole by mutableStateOf(false)
        targetCutout = UnderlayCutout(topHalfUntil { isWhole })
        overlayCutout = targetCutout
        showDialogOverHost()
        assertShows("the covered half" to { target.center + Offset(0f, target.height / 4) }, TARGET.tinted(TINT))

        isWhole = true

        assertShows("the whole target" to { target.center + Offset(0f, target.height / 4) }, TARGET)
    }

    @Test
    fun theUnderlayFollowsAShapeThatReadsState() {
        var isWhole by mutableStateOf(false)
        showDialogOverHost(shape = topHalfUntil { isWhole })
        val inTheLowerHalf = { target.center + Offset(0f, target.height) }
        assertShows("the host below the shape" to inTheLowerHalf, HOST)

        isWhole = true

        assertShows("the underlay over it" to inTheLowerHalf, HOST.tinted(TINT))
    }

    @Test
    fun aTargetInAScaledComposeViewIsCutOutAsItIsDrawn() {
        compose.runOnUiThread {
            compose.activity.findViewById<View>(android.R.id.content).run {
                scaleX = VIEW_SCALE
                scaleY = VIEW_SCALE
            }
        }
        showDialogOverHost()

        assertShows("the target" to { target.center }, TARGET)
        assertShows("the edge inside the target" to { target.centerLeft + Offset(EDGE_PX, 0f) }, TARGET)
        assertShows("the host beside it" to { target.beside() }, HOST.tinted(TINT))
    }

    @Test
    fun aTargetMovesFromOneCutoutToAnother() {
        targetCutout = UnderlayCutout()
        showDialogOverHost()
        assertShows("a target of another cutout" to { target.center }, TARGET.tinted(TINT))

        targetCutout = checkNotNull(overlayCutout)

        assertShows("the target" to { target.center }, TARGET)
    }

    @Test
    fun overlaysShareOneCutout() {
        systemBlur.switchOff()
        compose.setContent {
            HostWithTarget()
            repeat(2) {
                Dialog(onDismissRequest = {}, properties = FULL_WINDOW) {
                    DropTheWindowDim()
                    Box(Modifier.fillMaxSize().underlay())
                }
            }
        }

        assertShows("the host under both overlays" to { target.beside() }, HOST.tinted(TINT))
        assertShows("the target" to { target.center }, TARGET)
    }

    private fun assertTheTargetStaysSharp(liveSnapshot: Boolean) {
        showDialogOverHost(liveSnapshot)

        assertShows("the target" to { target.center }, TARGET)
        assertShows("the edge inside the target" to { target.centerLeft + Offset(EDGE_PX, 0f) }, TARGET)
        assertShows("the host beside it" to { target.beside() }, HOST.tinted(TINT))
        var besideTheEdge: Color? = null
        compose.awaitOrFail({ "nothing is blurred beside the target, it shows $besideTheEdge" }) {
            besideTheEdge = screenshot().colorAt(target.centerLeft - Offset(EDGE_PX, 0f))
            besideTheEdge?.let { it.blue > BLED_BLUE } == true
        }
    }

    private fun showDialogOverHost(
        liveSnapshot: Boolean = false,
        shape: Shape? = null,
        content: @Composable () -> Unit = { Target() },
    ) {
        systemBlur.switchOff()
        showDialog(liveSnapshot, shape) { HostWithTarget(content) }
        awaitSource(UnderlaySource.Snapshot)
        compose.waitForIdle()
    }

    private fun showDialog(liveSnapshot: Boolean, shape: Shape? = null, host: @Composable () -> Unit) = compose.setContent {
        host()
        Dialog(onDismissRequest = {}, properties = FULL_WINDOW) {
            DropTheWindowDim()
            Box(Modifier.fillMaxSize().underlay(liveSnapshot, shape).drawBehind { draws.incrementAndGet() })
        }
    }

    private fun Modifier.underlay(liveSnapshot: Boolean = false, shape: Shape? = null): Modifier = blurredUnderlay(
        blurRadius = 16.dp,
        tint = TINT,
        fallback = FALLBACK,
        liveSnapshot = liveSnapshot,
        shape = shape,
        progress = { progress },
        cutout = overlayCutout,
        onSourceChange = { reported += it },
    )

    @Composable
    private fun HostWithTarget(content: @Composable () -> Unit = { Target() }) =
        Box(Modifier.fillMaxSize().background(HOST), Alignment.Center) { content() }

    @Composable
    private fun Target(modifier: Modifier = Modifier) {
        if (isTargetComposed) {
            Box(
                modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) { if (isTargetPlaced) placeable.place(0, 0) }
                    }
                    .offset { targetOffset }
                    .targetBox()
                    .then(if (isTargetMarked) Modifier.underlayCutout(targetCutout) else Modifier),
            )
        }
    }

    private fun Modifier.targetBox(): Modifier = size(TARGET_SIZE)
        .onGloballyPositioned {
            val bounds = it.size.toSize().toRect()
            target = Rect(it.localToScreen(bounds.topLeft), it.localToScreen(bounds.bottomRight))
        }
        .background(TARGET)

    private fun Rect.beside(): Offset = Offset(center.x, top - height)

    private fun awaitSource(source: UnderlaySource) {
        compose.awaitOrFail({ "no $source, reported $reported" }) { reported.lastOrNull() == source }
    }

    private fun assertShows(place: Pair<String, () -> Offset>, expected: Color) {
        val (name, point) = place
        var shown: Color? = null
        compose.awaitOrFail({ "expected $expected at $name, the screen shows $shown at ${point()}" }) {
            shown = screenshot().colorAt(point())
            shown?.matches(expected) == true
        }
    }

    private fun settle() {
        compose.waitForIdle()
        SystemClock.sleep(SETTLE_MILLIS)
    }

    private companion object {
        val HOST = Color.Red
        val TARGET = Color.Blue
        val FALLBACK = Color.Yellow
        val TARGET_SIZE = 80.dp
        val STEP = 120.dp
        val FULL_WINDOW = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        val START_HALF: Shape = GenericShape { size, direction ->
            val left = if (direction == LayoutDirection.Rtl) size.width / 2 else 0f
            addRect(Rect(left, 0f, left + size.width / 2, size.height))
        }
        val RING: Shape = GenericShape { size, _ ->
            fillType = PathFillType.EvenOdd
            addRect(size.toRect())
            addRect(size.toRect().deflate(size.minDimension / 4))
        }

        fun topHalfUntil(isWhole: () -> Boolean): Shape = GenericShape { size, _ ->
            addRect(Rect(0f, 0f, size.width, if (isWhole()) size.height else size.height / 2))
        }

        const val VIEW_SCALE = 0.5f
        const val EDGE_PX = 3f
        const val BLED_BLUE = 0.1f
        const val MOVES = 12
        const val LIST_ITEMS = 60
        const val SETTLE_MILLIS = 500L
    }
}
