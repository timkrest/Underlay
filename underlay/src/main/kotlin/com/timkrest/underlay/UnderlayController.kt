// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.Rect
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toOffset
import androidx.core.content.getSystemService
import androidx.core.graphics.withClip
import com.timkrest.underlay.backdrop.BlurArea
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.backdrop.UnderlayBackdrop
import com.timkrest.underlay.blur.bestSnapshotBlurFor
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.HostSnapshot
import com.timkrest.underlay.window.DecorViewEvents
import com.timkrest.underlay.window.NextFrame
import com.timkrest.underlay.window.UnderlayWindows
import com.timkrest.underlay.window.WindowCapture
import com.timkrest.underlay.window.crossWindowBlurOrNull
import com.timkrest.underlay.window.isBlurReduced
import com.timkrest.underlay.window.liveHostOrNull
import com.timkrest.underlay.window.topLeftInWindow
import com.timkrest.underlay.window.topLeftOnScreen
import com.timkrest.underlay.window.windowTopLeftOnScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.plus
import kotlin.math.roundToInt

internal class UnderlayController(
    private val view: View,
    ownWindow: Window?,
    scope: CoroutineScope,
    private val offsetInView: () -> Offset = { Offset.Zero },
    private val shapeClip: () -> UnderlayClip?,
    private val cutout: () -> UnderlayCutout?,
    private val onSourceChange: (UnderlaySource) -> Unit,
    private val onRedraw: () -> Unit,
) {

    private val onMain = scope + Dispatchers.Main.immediate
    private val fader = SnapshotFader(onMain, onRedraw)
    private val windowManager = view.context.getSystemService<WindowManager>()
    private val windows = UnderlayWindows.resolve(view, windowManager, ownWindow)
    private val liveRedraw = NextFrame(onRedraw)
    private val cutoutCheckAfterLayoutInDraw = NextFrame(::redrawIfCutoutMoved)
    private val backdrop = UnderlayBackdrop(
        systemBlur = crossWindowBlurOrNull(windows.overlay, windowManager),
        snapshot = windows.host?.let { host ->
            { onChange -> HostSnapshot(WindowCapture(host, ::mayBlurHost), bestSnapshotBlurFor(view), onMain, onChange) }
        },
        liveHost = liveHostOrNull(windows.host, view, ::mayBlurHost),
        hostEvents = windows.host?.let { host ->
            { onResize, onDraw -> DecorViewEvents(host.decorView, onResize, onDraw, ::recheckHost) }
        },
        onChange = ::onBackdropChange,
        onLiveHostDrawn = liveRedraw::request,
    )
    private val observedTree = view.viewTreeObserver
    private val beforeDraw = ViewTreeObserver.OnPreDrawListener {
        onBeforeDraw()
        true
    }
    private var redrawnOrigin: IntOffset? = null
    private var redrawnCutout: CutoutPlacement? = null
    private var radius = BlurRadius.None
    private var progress = UnderlayProgress.Complete

    var source: UnderlaySource? = null
        private set

    val image: HostImage? get() = backdrop.image

    fun start(radius: BlurRadius, isLive: Boolean, progress: UnderlayProgress) {
        this.radius = radius
        this.progress = progress
        observedTree.addOnPreDrawListener(beforeDraw)
        backdrop.start(progress.radiusOf(radius), isLive, blurArea())
    }

    fun release() {
        val tree = observedTree.takeIf(ViewTreeObserver::isAlive) ?: view.viewTreeObserver
        tree.removeOnPreDrawListener(beforeDraw)
        backdrop.release()
        liveRedraw.cancel()
        cutoutCheckAfterLayoutInDraw.cancel()
        fader.stop()
        source = null
    }

    fun drawSnapshot(canvas: Canvas, area: Rect, clip: Path?, colorFilter: ColorFilter?, alpha: Int) {
        val image = image ?: return
        val origin = originInHost() ?: return

        redrawnOrigin = origin
        val imageAlpha = (fader.alpha * progress.snapshotOpacity(radius) * alpha).roundToInt()
        if (imageAlpha == 0) return

        canvas.withClip(area) {
            if (clip != null) clipPath(clip)
            image.draw(this, area, origin, colorFilter, imageAlpha)
        }
    }

    fun cutoutToDraw(): CutoutPlacement? = placedCutout().also { redrawnCutout = it }

    fun setRadius(radius: BlurRadius) {
        this.radius = radius
        backdrop.setRadius(progress.radiusOf(radius))
    }

    fun setProgress(progress: UnderlayProgress) {
        if (progress == this.progress) return

        this.progress = progress
        backdrop.setRadius(progress.radiusOf(radius))
        onRedraw()
    }

    fun setLive(isLive: Boolean) = backdrop.setLive(isLive)

    fun recapture() = backdrop.recapture()

    private fun mayBlurHost(): Boolean = windows.mayShowHost() && !view.context.isBlurReduced()

    private fun recheckHost() {
        backdrop.recheckHost()
        if (cutout() != null) cutoutCheckAfterLayoutInDraw.request()
    }

    private fun onBeforeDraw() {
        backdrop.setArea(blurArea())
        backdrop.reassertSystemBlur()
        recheckHost()
        if (source == UnderlaySource.Snapshot) redrawIfMoved()
        redrawIfCutoutMoved()
    }

    private fun redrawIfMoved() {
        val origin = originInHost()
        if (origin == redrawnOrigin) return

        redrawnOrigin = origin
        onRedraw()
    }

    private fun redrawIfCutoutMoved() {
        val cutout = placedCutout()
        if (cutout == redrawnCutout) return

        redrawnCutout = cutout
        onRedraw()
    }

    private fun placedCutout(): CutoutPlacement? = cutout()?.placementOnScreen()?.relativeTo(originOnScreen().toOffset())

    private fun blurArea(): BlurArea {
        if (cutout() != null) return BlurArea.SnapshotOnly

        val clip = shapeClip() ?: return BlurArea.BehindWindow
        val root = view.rootView
        val topLeft = view.topLeftInWindow() + offsetInView().round()

        return BlurArea.underShape(clip.uniformCornerRadiusPx, IntRect(topLeft, clip.size), IntSize(root.width, root.height))
    }

    private fun originInHost(): IntOffset? {
        val host = windows.host ?: return null

        return originOnScreen() - host.decorView.windowTopLeftOnScreen()
    }

    private fun originOnScreen(): IntOffset = view.topLeftOnScreen() + offsetInView().round()

    private fun onBackdropChange() {
        val wasShowingSnapshot = source == UnderlaySource.Snapshot

        report(backdrop.source)
        if (!wasShowingSnapshot && source == UnderlaySource.Snapshot) fader.fadeIn(view.context.animatorDurationScale())
        onRedraw()
    }

    private fun report(source: UnderlaySource) {
        if (source == this.source) return

        this.source = source
        onSourceChange(source)
    }
}
