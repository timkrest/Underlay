// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.Gravity
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewTreeObserver
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.timkrest.underlay.snapshot.LiveHost
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class LiveUnderlayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private var hostColor by mutableStateOf(HOST)
    private val shift = mutableFloatStateOf(0f)
    private var squareColor by mutableStateOf(SQUARE)
    private val reported = CopyOnWriteArrayList<UnderlaySource>()
    private var dismiss: () -> Unit = {}
    private lateinit var overlay: View

    @Before
    fun leaveTheSystemBlurOut() {
        assumeTrue("the host is drawn live on the GPU from API 31", Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        systemBlur.switchOff()
    }

    @After
    fun closeTheOverlayAndStopTheHost() {
        compose.runOnUiThread {
            dismiss()
            compose.activity.setContentView(View(compose.activity))
        }
    }

    @Test
    fun aLiveUnderlayInAPopupFollowsTheHost() = assertTheLiveHostFollowsTheHost(::showInPopupWindow)

    @Test
    fun aLiveUnderlayInADialogFollowsTheHost() = assertTheLiveHostFollowsTheHost(::showInDialog)

    @Test
    fun aViewHostMovingEveryFrameKeepsDrawing() {
        val square = showViewHost()
        showInPopupWindow()
        awaitTheLiveHost()
        val start = compose.runOnUiThread { square.centerInWindow() }

        val cleanAfterAMove = moveEveryFrame { isAway ->
            square.translationX = if (isAway) SHIFT_PX else 0f
            square.setBackgroundColor(colorAt(isAway).toArgb())
        }

        assertEquals(0, cleanAfterAMove, "the host decor reported nothing pending right after a move")
        assertTheHostWindowShowsTheSquareMovedFrom(start)
    }

    @Test
    fun aComposeHostMovingEveryFrameKeepsDrawing() {
        var start: Offset? = null
        compose.setContent {
            Box(Modifier.fillMaxSize().background(HOST)) {
                Box(
                    Modifier
                        .padding(SQUARE_INSET)
                        .size(SQUARE_SIZE)
                        .onGloballyPositioned { start = it.positionInWindow() + Offset(it.size.width / 2f, it.size.height / 2f) }
                        .graphicsLayer { translationX = shift.floatValue }
                        .drawBehind { drawRect(squareColor) },
                )
            }
        }
        compose.waitForIdle()
        showInPopupWindow()
        awaitTheLiveHost()
        val squareAtStart = assertNotNull(start, "the square was never positioned")

        val cleanAfterAMove = moveEveryFrame { isAway ->
            shift.floatValue = if (isAway) SHIFT_PX else 0f
            squareColor = colorAt(isAway)
            Snapshot.sendApplyNotifications()
        }

        assertEquals(0, cleanAfterAMove, "the host decor reported nothing pending right after a move")
        assertTheHostWindowShowsTheSquareMovedFrom(squareAtStart)
    }

    @Test
    fun aLiveUnderlayFollowsAHostThatNeverStopsDrawing() {
        val square = showViewHost()
        showInPopupWindow()
        awaitTheLiveHost()
        awaitBackdropOf(HOST)

        compose.onEveryFrame(square::invalidate) {
            SystemClock.sleep(SETTLE_MILLIS)
            compose.runOnUiThread { (square.parent as View).setBackgroundColor(Color.Green.toArgb()) }
            awaitBackdropOf(Color.Green)
        }
    }

    @Test
    fun aLiveUnderlayOpensOverAHostThatRedrawsFromItsOwnDraw() =
        assertALiveUnderlayOpensOver { context -> SelfDrivenView(context) { invalidate() } }

    @Test
    fun aLiveUnderlayOpensOverAHostThatNeverStopsLayingOut() = assertALiveUnderlayOpensOver { context ->
        SelfDrivenView(context) {
            invalidate()
            requestLayout()
        }
    }

    @Test
    fun aLiveUnderlayNeverDrawsAHostViewBeforeItsLayout() {
        var drawsBeforeLayout = 0
        val animated = compose.runOnUiThread {
            SelfDrivenView(compose.activity) { if (isLayoutRequested) drawsBeforeLayout++ }.also(::showHostWith)
        }

        compose.onEveryFrame({
            animated.invalidate()
            animated.requestLayout()
        }) {
            SystemClock.sleep(SETTLE_MILLIS)
            showInPopupWindow()
            awaitTheLiveHost()
            awaitBackdropOf(HOST)
        }

        assertEquals(0, compose.runOnUiThread { drawsBeforeLayout }, "the overlay drew a view that waited for its layout")
    }

    @Test
    fun anAnimatingHostUnderALiveUnderlayRepaintsOnlyWhatChanged() {
        val square = showViewHost()
        val repaints = AtomicInteger()
        compose.runOnUiThread {
            val decorView = compose.activity.window.decorView
            decorView.overlay.add(DrawCounter(repaints) { canvas -> canvas.width >= decorView.width })
        }
        showInPopupWindow()
        awaitTheLiveHost()

        compose.onEveryFrame(square::invalidate) {
            awaitBackdropOf(HOST)
            SystemClock.sleep(SETTLE_MILLIS)
            val repainted = repaints.get()

            val draws = countDrawsOver(ANIMATED_FRAMES)

            val wholeRepaints = repaints.get() - repainted
            assertTrue(draws.overlay > ANIMATED_FRAMES / 2, "the overlay did not follow the host: $draws")
            assertTrue(wholeRepaints <= ANIMATED_FRAMES / 10, "the host repainted whole $wholeRepaints times over $draws")
        }
    }

    @Test
    fun aLiveUnderlayOnASoftwareLayerFollowsTheHost() = assertASoftwareLayerFollowsTheHost(
        layerOwner = { overlay },
        isLayerSetBeforeShowing = true,
    )

    @Test
    fun aLiveUnderlayInsideASoftwareLayerFollowsTheHost() = assertASoftwareLayerFollowsTheHost(
        layerOwner = { overlay.parent as View },
        isLayerSetBeforeShowing = true,
    )

    @Test
    fun aLiveUnderlayMovedToASoftwareLayerFollowsTheHost() = assertASoftwareLayerFollowsTheHost(
        layerOwner = { overlay.parent as View },
        isLayerSetBeforeShowing = false,
    )

    @Test
    fun aMovedLiveUnderlayInAnInvisibleParentGoesQuiet() {
        showHalvedHost()
        val popup = showInPopupWindow()
        awaitTheLiveHost()
        val parent = overlay.parent as View

        compose.runOnUiThread { parent.visibility = View.INVISIBLE }
        SystemClock.sleep(SETTLE_MILLIS)
        compose.runOnUiThread { popup.update(compose.activity.window.decorView.width / 4, 0, CONTENT_PX, CONTENT_PX) }
        SystemClock.sleep(SETTLE_MILLIS)

        assertEquals(Draws(host = 0, overlay = 0), countDrawsOver(QUIET_FRAMES), "an invisible underlay kept drawing")

        compose.runOnUiThread { parent.visibility = View.VISIBLE }
        awaitBackdropOf(RIGHT_HALF)
    }

    @Test
    fun aRoundedLiveUnderlayBlursTheHostRightUnderIt() = assertARoundedUnderlayBlursTheHostRightUnderIt(liveSnapshot = true)

    @Test
    fun aRoundedSnapshotBlursTheHostRightUnderIt() = assertARoundedUnderlayBlursTheHostRightUnderIt(liveSnapshot = false)

    @Test
    fun aMovedLiveUnderlayShowsTheHostUnderItsNewPlace() {
        showHalvedHost()
        val popup = showInPopupWindow()
        awaitTheLiveHost()

        compose.runOnUiThread { popup.update(-compose.activity.window.decorView.width / 4, 0, CONTENT_PX, CONTENT_PX) }
        awaitBackdropOf(HOST)

        compose.runOnUiThread { popup.update(compose.activity.window.decorView.width / 4, 0, CONTENT_PX, CONTENT_PX) }
        awaitBackdropOf(RIGHT_HALF)
    }

    @Test
    fun anOverlayRedrawingOverAStillHostKeepsItsRecording() {
        showViewHost()
        val recordings = countHostRecordings()
        showInPopupWindow()
        awaitTheLiveHost()
        awaitBackdropOf(HOST)
        SystemClock.sleep(SETTLE_MILLIS)
        val recorded = recordings.get()

        moveEveryFrame {}

        assertEquals(recorded, recordings.get(), "the host was recorded again without drawing")
        assertTrue(recorded > 0, "the host was never recorded")
    }

    @Test
    fun aComposeOverlayRecordsTheHostOnTheGpu() {
        val recordings = countHostRecordings()

        compose.setContent {
            Box(Modifier.fillMaxSize().background(HOST))
            Popup {
                Box(
                    Modifier
                        .size(BACKDROP_SIZE)
                        .blurredUnderlay(16.dp, TINT, FALLBACK, liveSnapshot = true, onSourceChange = { reported += it }),
                )
            }
        }

        compose.awaitOrFail({ "the host was never recorded, reported $reported" }) { recordings.get() > 0 }
    }

    @Test
    fun aLiveUnderlayComesBackFromTheBackground() = assertTheBackdropComesBackFromTheBackground(liveSnapshot = true)

    @Test
    fun theBackgroundLeavesTheSourceOfALiveUnderlayAlone() {
        showViewHost()
        showInPopupWindow()
        awaitTheLiveHost()
        val reportedBeforeLeaving = reported.toList()

        compose.whileInTheBackground { }
        awaitBackdropOf(HOST)

        assertEquals(reportedBeforeLeaving, reported.toList())
    }

    @Test
    fun aSnapshotComesBackFromTheBackground() = assertTheBackdropComesBackFromTheBackground(liveSnapshot = false)

    @Test
    fun anInvisibleTextureViewLeavesTheHostLiveUntilItShows() {
        val texture = addToTheHost(showViewHost()) { context -> TextureView(context).apply { visibility = View.INVISIBLE } }
        showInPopupWindow()
        awaitTheLiveHost()

        compose.runOnUiThread { texture.visibility = View.VISIBLE }

        awaitTheCapture()
    }

    @Test
    fun aStillHostUnderALiveUnderlayGoesQuiet() {
        showViewHost()
        showInPopupWindow()
        awaitTheLiveHost()
        awaitBackdropOf(HOST)
        SystemClock.sleep(SETTLE_MILLIS)

        val draws = countDrawsOver(QUIET_FRAMES)

        assertEquals(Draws(host = 0, overlay = 0), draws, "a still host kept drawing, ${backdropState()}")
    }

    @Test
    fun anOverlayDismissedFromTheHostsDrawLetsTheHostGoOn() {
        val square = showViewHost()
        showInPopupWindow()
        awaitTheLiveHost()
        val dismissed = CountDownLatch(1)
        var failure: Throwable? = null
        compose.runOnUiThread {
            compose.activity.window.decorView.viewTreeObserver.addOnDrawListener {
                if (dismissed.count > 0) failure = runCatching(dismiss).exceptionOrNull()
                dismissed.countDown()
            }
            square.invalidate()
        }

        assertTrue(dismissed.await(MOVES_TIMEOUT_SECONDS, TimeUnit.SECONDS), "the host never drew")
        assertNull(compose.runOnUiThread { failure }, "the overlay was not let go of")
    }

    @Test
    fun aHostWithASurfaceViewIsCaptured() = assertTheHostIsCapturedWith(::SurfaceView)

    @Test
    fun aHostWithATextureViewIsCaptured() = assertTheHostIsCapturedWith(::TextureView)

    @Test
    fun aHostWithAWebViewIsCaptured() = assertTheHostIsCapturedWith(::WebView)

    @Test
    fun aTextureViewScrolledIntoTheHostIsCaptured() {
        val list = compose.runOnUiThread {
            ScrollingFrame(compose.activity).apply {
                setBackgroundColor(HOST.toArgb())
                compose.activity.setContentView(this)
            }
        }
        showInPopupWindow()
        awaitTheLiveHost()

        compose.runOnUiThread { list.scrollIn(TextureView(compose.activity), SURFACE_PX) }

        awaitTheCapture()
    }

    @Test
    fun aTextureViewJoiningTheHostIsCaptured() {
        val square = showViewHost()
        showInPopupWindow()
        awaitTheLiveHost()

        addToTheHost(square, ::TextureView)

        awaitTheCapture()
    }

    private fun assertTheBackdropComesBackFromTheBackground(liveSnapshot: Boolean) {
        val underlay = showRoundedUnderlayOnTheRight(showHalvedHost(), liveSnapshot)
        val blurredHost = RIGHT_HALF.tinted(TINT)
        fun awaitTheBlurredHost(moment: String) = compose.awaitOrFail({ "no $blurredHost backdrop $moment" }) {
            screenshot().colorAt(underlay.centerOnScreen()).matches(blurredHost)
        }
        awaitTheBlurredHost("before leaving")

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        SystemClock.sleep(SETTLE_MILLIS)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        awaitTheBlurredHost("after coming back")
    }

    private fun assertARoundedUnderlayBlursTheHostRightUnderIt(liveSnapshot: Boolean) {
        val hostWidth = showHalvedHost()
        val underlay = showRoundedUnderlayOnTheRight(hostWidth, liveSnapshot)
        if (liveSnapshot) awaitTheLiveHost() else awaitTheCapture()

        val blurredHost = RIGHT_HALF.tinted(TINT)
        compose.awaitOrFail({ "no $blurredHost backdrop at the centre, ${backdropState()}" }) {
            screenshot().colorAt(underlay.centerOnScreen()).matches(blurredHost)
        }
        val (left, top) = compose.runOnUiThread { IntArray(2).also(underlay::getLocationOnScreen) }
        val inTheCorner = screenshot().colorAt(Offset(left + CORNER_INSET_PX, top + CORNER_INSET_PX))
        assertTrue(inTheCorner.matches(BEHIND_THE_BACKDROP), "the corner outside the clip shows $inTheCorner")
    }

    private fun assertTheLiveHostFollowsTheHost(show: () -> Unit) {
        compose.setContent { Box(Modifier.fillMaxSize().background(hostColor)) }
        compose.waitForIdle()
        show()
        awaitTheLiveHost()
        awaitBackdropOf(HOST)

        hostColor = Color.Blue
        awaitBackdropOf(Color.Blue)

        hostColor = Color.Yellow
        awaitBackdropOf(Color.Yellow)
        assertTrue(drawsTheHostLive(), "the underlay stopped drawing the host live, reported $reported")
    }

    private fun assertALiveUnderlayOpensOver(view: (Context) -> View) {
        val animated = compose.runOnUiThread { view(compose.activity).also(::showHostWith) }
        SystemClock.sleep(SETTLE_MILLIS)

        showInPopupWindow()
        awaitTheLiveHost()
        awaitBackdropOf(HOST)

        compose.runOnUiThread { (animated.parent as View).setBackgroundColor(Color.Blue.toArgb()) }
        awaitBackdropOf(Color.Blue)
        assertTrue(drawsTheHostLive(), "the underlay stopped drawing the host live, reported $reported")
    }

    private fun assertASoftwareLayerFollowsTheHost(layerOwner: () -> View, isLayerSetBeforeShowing: Boolean) {
        val square = showViewHost()
        fun switchToASoftwareLayer() = layerOwner().setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        if (isLayerSetBeforeShowing) {
            showInPopupWindow(beforeShowing = ::switchToASoftwareLayer)
        } else {
            showInPopupWindow()
            awaitTheLiveHost()
            awaitBackdropOf(HOST)
            compose.runOnUiThread { switchToASoftwareLayer() }
        }
        awaitBackdropOf(HOST)

        compose.runOnUiThread { (square.parent as View).setBackgroundColor(Color.Blue.toArgb()) }
        awaitBackdropOf(Color.Blue)
    }

    private fun assertTheHostIsCapturedWith(view: (Context) -> View) {
        addToTheHost(showViewHost(), view)
        showInPopupWindow()

        awaitTheCapture()
        compose.awaitOrFail({ "no backdrop over a host with a surface, ${backdropState()}" }) {
            screenshot().colorAt(overlay.centerOnScreen()).matches(HOST.tinted(TINT))
        }
    }

    private fun moveEveryFrame(move: (isAway: Boolean) -> Unit): Int {
        val moved = CountDownLatch(1)
        var cleanAfterAMove = 0
        compose.runOnUiThread {
            val decorView = compose.activity.window.decorView
            val choreographer = Choreographer.getInstance()
            var movesLeft = MOVES
            choreographer.postFrameCallback(
                object : Choreographer.FrameCallback {
                    override fun doFrame(frameTimeNanos: Long) {
                        overlay.invalidate()
                        move((MOVES - movesLeft) % 2 == 0)
                        if (!decorView.isDirty) cleanAfterAMove++
                        movesLeft--
                        if (movesLeft > 0) choreographer.postFrameCallback(this) else moved.countDown()
                    }
                },
            )
        }
        assertTrue(moved.await(MOVES_TIMEOUT_SECONDS, TimeUnit.SECONDS), "the host never finished moving")

        return cleanAfterAMove
    }

    private fun countDrawsOver(frames: Int): Draws {
        val counted = CountDownLatch(1)
        var hostDraws = 0
        var overlayDraws = 0
        val hostListener = ViewTreeObserver.OnDrawListener { hostDraws++ }
        val overlayListener = ViewTreeObserver.OnDrawListener { overlayDraws++ }
        compose.runOnUiThread {
            val hostTree = compose.activity.window.decorView.viewTreeObserver
            val overlayTree = overlay.viewTreeObserver
            hostTree.addOnDrawListener(hostListener)
            overlayTree.addOnDrawListener(overlayListener)
            val choreographer = Choreographer.getInstance()
            var framesLeft = frames
            choreographer.postFrameCallback(
                object : Choreographer.FrameCallback {
                    override fun doFrame(frameTimeNanos: Long) {
                        framesLeft--
                        if (framesLeft > 0) return choreographer.postFrameCallback(this)

                        hostTree.removeOnDrawListener(hostListener)
                        overlayTree.removeOnDrawListener(overlayListener)
                        counted.countDown()
                    }
                },
            )
        }
        assertTrue(counted.await(MOVES_TIMEOUT_SECONDS, TimeUnit.SECONDS), "the frames were never counted")

        return compose.runOnUiThread { Draws(hostDraws, overlayDraws) }
    }

    private fun assertTheHostWindowShowsTheSquareMovedFrom(start: Offset) {
        SystemClock.sleep(SETTLE_MILLIS)
        val hostWindow = copyHostWindow()

        val left = Color(hostWindow.getPixel(start.x.roundToInt(), start.y.roundToInt()))
        val moved = Color(hostWindow.getPixel((start.x + SHIFT_PX).roundToInt(), start.y.roundToInt()))
        assertTrue(
            left.matches(HOST) && moved.matches(SQUARE),
            "the host window shows $left where the square was and $moved where it moved, ${backdropState()}",
        )
    }

    private fun colorAt(isAway: Boolean): Color = if (isAway) SQUARE else SQUARE_AT_HOME

    private fun copyHostWindow(): Bitmap {
        val window = compose.activity.window
        val copied = CountDownLatch(1)
        var result = PixelCopy.ERROR_UNKNOWN
        val destination = compose.runOnUiThread { createBitmap(window.decorView.width, window.decorView.height) }
        compose.runOnUiThread {
            PixelCopy.request(
                window,
                destination,
                { copyResult ->
                    result = copyResult
                    copied.countDown()
                },
                Handler(Looper.getMainLooper()),
            )
        }
        assertTrue(copied.await(MOVES_TIMEOUT_SECONDS, TimeUnit.SECONDS), "the host window was never copied")
        assertEquals(PixelCopy.SUCCESS, result, "the host window could not be copied")

        return destination
    }

    private fun showViewHost(): View = compose.runOnUiThread {
        View(compose.activity).apply { setBackgroundColor(SQUARE.toArgb()) }.also(::showHostWith)
    }

    private fun showHostWith(square: View) {
        val activity = compose.activity
        val host = FrameLayout(activity).apply {
            setBackgroundColor(HOST.toArgb())
            val inset = SQUARE_INSET_PX
            addView(square, FrameLayout.LayoutParams(SQUARE_PX, SQUARE_PX).apply { setMargins(inset, inset, 0, 0) })
        }
        activity.setContentView(host)
    }

    private fun showHalvedHost(): Int {
        compose.runOnUiThread {
            val activity = compose.activity
            val halves = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(View(activity).apply { setBackgroundColor(HOST.toArgb()) }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
                addView(View(activity).apply { setBackgroundColor(RIGHT_HALF.toArgb()) }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
            }
            activity.setContentView(halves)
        }
        compose.waitForIdle()

        return compose.runOnUiThread { compose.activity.window.decorView.width }
    }

    private fun showRoundedUnderlayOnTheRight(hostWidth: Int, liveSnapshot: Boolean): View = compose.runOnUiThread {
        val activity = compose.activity
        val size = hostWidth / UNDERLAYS_ACROSS_THE_HOST
        val popupWidth = hostWidth * POPUP_SHARE_OF_THE_HOST_WIDTH
        val underlay = View(activity)
        val content = FrameLayout(activity).apply {
            setBackgroundColor(BEHIND_THE_BACKDROP.toArgb())
            addView(underlay, FrameLayout.LayoutParams(size, size).apply { setMargins(popupWidth.toInt() - size, size / 2, 0, 0) })
        }
        overlay = underlay
        underlay.blurredUnderlay(
            blurRadius = BLUR_PX,
            tint = TINT.toArgb(),
            fallback = FALLBACK.toArgb(),
            liveSnapshot = liveSnapshot,
            onSourceChange = { reported += it },
        ).cornerRadius = size / CORNER_RADII_ACROSS_THE_UNDERLAY
        val popup = PopupWindow(content, popupWidth.toInt(), size * 2)
        popup.showAtLocation(activity.window.decorView, Gravity.CENTER, 0, 0)
        dismiss = popup::dismiss
        underlay
    }

    private fun addToTheHost(square: View, view: (Context) -> View): View = compose.runOnUiThread {
        val host = square.parent as ViewGroup
        view(compose.activity).also { host.addView(it, FrameLayout.LayoutParams(SURFACE_PX, SURFACE_PX, Gravity.BOTTOM)) }
    }

    private fun countHostRecordings(): AtomicInteger {
        val recordings = AtomicInteger()
        compose.runOnUiThread {
            val decorView = compose.activity.window.decorView
            decorView.overlay.add(DrawCounter(recordings) { canvas -> canvas.width < decorView.width })
        }

        return recordings
    }

    private fun showInPopupWindow(): PopupWindow = showInPopupWindow(beforeShowing = {})

    private fun showInPopupWindow(beforeShowing: () -> Unit): PopupWindow = compose.runOnUiThread {
        val content = opaqueContentWithTheUnderlay()
        beforeShowing()
        val popup = PopupWindow(content, CONTENT_PX, CONTENT_PX)
        popup.showAtLocation(compose.activity.window.decorView, Gravity.CENTER, 0, 0)
        dismiss = popup::dismiss
        popup
    }

    private fun showInDialog() {
        compose.runOnUiThread {
            val dialog = Dialog(compose.activity).apply {
                setContentView(opaqueContentWithTheUnderlay(), ViewGroup.LayoutParams(CONTENT_PX, CONTENT_PX))
                window?.setDimAmount(0f)
                window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                show()
            }
            dismiss = dialog::dismiss
        }
    }

    private fun opaqueContentWithTheUnderlay(): View {
        overlay = View(compose.activity)
        overlay.blurredUnderlay(
            blurRadius = BLUR_PX,
            tint = TINT.toArgb(),
            fallback = FALLBACK.toArgb(),
            liveSnapshot = true,
            onSourceChange = { reported += it },
        )

        return FrameLayout(compose.activity).apply {
            setBackgroundColor(BEHIND_THE_BACKDROP.toArgb())
            addView(this@LiveUnderlayTest.overlay)
        }
    }

    private fun awaitTheLiveHost() {
        compose.awaitOrFail({ "the host is not drawn live, ${backdropState()}" }, ::drawsTheHostLive)
    }

    private fun awaitTheCapture() {
        compose.awaitOrFail({ "the host is not captured, ${backdropState()}" }) {
            compose.runOnUiThread { controller()?.image.let { it != null && it !is LiveHost } }
        }
    }

    private fun awaitBackdropOf(host: Color) {
        val expected = host.tinted(TINT)
        compose.awaitOrFail({ "no $expected backdrop over the $host host, ${backdropState()}" }) {
            screenshot().colorAt(overlay.centerOnScreen()).matches(expected)
        }
    }

    private fun backdropState(): String {
        val drawn = screenshot().colorAt(overlay.centerOnScreen())

        return "backdrop is $drawn, drawn live ${drawsTheHostLive()}, reported $reported"
    }

    private fun drawsTheHostLive(): Boolean = compose.runOnUiThread { controller()?.image is LiveHost }

    private fun controller(): UnderlayController? = (overlay.background as? UnderlayDrawable)?.controller

    private fun View.centerInWindow(): Offset {
        val location = IntArray(2)
        getLocationInWindow(location)

        return Offset(location[0] + width / 2f, location[1] + height / 2f)
    }

    private fun View.centerOnScreen(): Offset = compose.runOnUiThread {
        val location = IntArray(2)
        getLocationOnScreen(location)
        Offset(location[0] + width / 2f, location[1] + height / 2f)
    }

    private data class Draws(val host: Int, val overlay: Int)

    private companion object {
        val HOST = Color.Red
        val RIGHT_HALF = Color.Blue
        val SQUARE = Color.Blue
        val SQUARE_AT_HOME = Color.Cyan
        val FALLBACK = Color.Yellow
        val SQUARE_INSET = 16.dp
        val SQUARE_SIZE = 24.dp
        const val SQUARE_INSET_PX = 16
        const val SQUARE_PX = 24
        const val SURFACE_PX = 32
        const val SHIFT_PX = 160f
        const val CONTENT_PX = 120
        const val MOVES = 61
        const val MOVES_TIMEOUT_SECONDS = 10L
        const val SETTLE_MILLIS = 300L
        const val QUIET_FRAMES = 30
        const val ANIMATED_FRAMES = 60
        const val BLUR_PX = 16f
        const val UNDERLAYS_ACROSS_THE_HOST = 5
        const val POPUP_SHARE_OF_THE_HOST_WIDTH = 0.75f
        const val CORNER_RADII_ACROSS_THE_UNDERLAY = 3f
        const val CORNER_INSET_PX = 2f
    }
}

private class DrawCounter(private val draws: AtomicInteger, private val isCounted: (Canvas) -> Boolean) :
    ColorDrawable(android.graphics.Color.TRANSPARENT) {

    override fun draw(canvas: Canvas) {
        if (isCounted(canvas)) draws.incrementAndGet()
    }
}

private class SelfDrivenView(context: Context, private val onEveryDraw: View.() -> Unit) : View(context) {

    override fun onDraw(canvas: Canvas) = onEveryDraw()
}

private class ScrollingFrame(context: Context) : FrameLayout(context) {

    private var isScrolling = false

    fun scrollIn(child: View, sizePx: Int) {
        isScrolling = true
        addView(child, sizePx, sizePx)
        isScrolling = false
        val exactly = MeasureSpec.makeMeasureSpec(sizePx, MeasureSpec.EXACTLY)
        child.measure(exactly, exactly)
        child.layout(0, 0, sizePx, sizePx)
    }

    override fun requestLayout() {
        if (!isScrolling) super.requestLayout()
    }
}
