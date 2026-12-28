// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.toSize
import androidx.core.content.getSystemService
import androidx.core.graphics.withClip
import androidx.core.graphics.withMatrix
import com.timkrest.underlay.backdrop.BlurArea
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.backdrop.UnderlayBackdrop
import com.timkrest.underlay.blur.bestSnapshotBlurFor
import com.timkrest.underlay.edge.EdgeLook
import com.timkrest.underlay.edge.edgeLensOrNull
import com.timkrest.underlay.luminance.LuminanceMeter
import com.timkrest.underlay.snapshot.GpuHostImage
import com.timkrest.underlay.snapshot.HostColors
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.HostSnapshot
import com.timkrest.underlay.window.DecorViewEvents
import com.timkrest.underlay.window.NextFrame
import com.timkrest.underlay.window.UnderlayWindows
import com.timkrest.underlay.window.WindowCapture
import com.timkrest.underlay.window.crossWindowBlurOrNull
import com.timkrest.underlay.window.fromScreenTo
import com.timkrest.underlay.window.inverseOrNull
import com.timkrest.underlay.window.isBlurReduced
import com.timkrest.underlay.window.isDrawnOnTheGpu
import com.timkrest.underlay.window.liveHostOrNull
import com.timkrest.underlay.window.mapped
import com.timkrest.underlay.window.mappedOut
import com.timkrest.underlay.window.matrixToScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.plus
import kotlin.math.roundToInt

internal class UnderlayController(
    private val view: View,
    ownWindow: Window?,
    scope: CoroutineScope,
    private val matrixToScreen: () -> Matrix = view::matrixToScreen,
    private val shapeClip: () -> UnderlayClip,
    private val cutout: () -> UnderlayCutout?,
    private val edge: () -> EdgeLook?,
    private val look: () -> UnderlayLook,
    private val onSourceChange: (UnderlaySource) -> Unit,
    private val onLuminanceChange: (Float) -> Unit,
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
        onHostDrawn = { luminance?.measure() },
    )
    private val edgeLens = edgeLensOrNull(view)
    private val observedTree = view.viewTreeObserver
    private val beforeDraw = ViewTreeObserver.OnPreDrawListener {
        onBeforeDraw()
        true
    }
    private var luminance: LuminanceMeter? = null
    private var redrawnMatrix: Matrix? = null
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
        luminance?.cancel()
        source = null
    }

    fun drawSnapshot(canvas: Canvas, area: Rect, clip: UnderlayClip, colors: HostColors, alpha: Int) {
        val image = image ?: return
        val toHost = matrixToHost() ?: return

        redrawnMatrix = toHost
        val fromHost = toHost.inverseOrNull() ?: return
        val imageAlpha = (fader.alpha * progress.snapshotOpacity(radius) * alpha).roundToInt()
        if (imageAlpha == 0) return

        val areaInHost = toHost.mappedOut(area)
        canvas.withClip(area) {
            if (clip is UnderlayClip.Outlined) clipPath(clip.path)
            withMatrix(fromHost) { image.draw(this, areaInHost, colors, imageAlpha) }
            if (isHardwareAccelerated && image is GpuHostImage) {
                drawEdge(IntSize(area.width(), area.height()), clip, imageAlpha) { sigma ->
                    concat(fromHost)
                    image.drawForTheEdge(this, areaInHost, colors, sigma)
                }
            }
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

    fun setMeasured(isMeasured: Boolean) {
        if (isMeasured == (luminance != null)) return

        luminance?.cancel()
        luminance = if (isMeasured) luminanceMeter() else null
        backdrop.setMeasured(isMeasured)
        luminance?.catchUp()
    }

    fun recapture() = backdrop.recapture()

    private fun luminanceMeter() = LuminanceMeter(
        scope = onMain,
        source = { source },
        look = look,
        areaInHost = ::areaInHost,
        hostPixels = backdrop::hostPixels,
        onChange = onLuminanceChange,
    )

    private fun areaInHost(): Rect? {
        val size = shapeClip().size
        return matrixToHost()?.mappedOut(Rect(0, 0, size.width, size.height))
    }

    private fun Canvas.drawEdge(size: IntSize, clip: UnderlayClip, alpha: Int, drawHost: Canvas.(sigma: Float) -> Unit) {
        val look = edge() ?: return
        val corners = clip.corners ?: return

        edgeLens?.draw(this, size, corners, progress.edgeOf(look), progress.alphaOf(alpha), drawHost)
    }

    private fun drawsEdgeOver(clip: UnderlayClip): Boolean =
        edgeLens != null && edge() != null && clip.corners != null && view.isDrawnOnTheGpu()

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
        luminance?.catchUp()
    }

    private fun redrawIfMoved() {
        val matrix = matrixToHost()
        if (matrix == redrawnMatrix) return

        redrawnMatrix = matrix
        onRedraw()
    }

    private fun redrawIfCutoutMoved() {
        val cutout = placedCutout()
        if (cutout == redrawnCutout) return

        redrawnCutout = cutout
        onRedraw()
    }

    private fun placedCutout(): CutoutPlacement? {
        val onScreen = cutout()?.placementOnScreen() ?: return null
        return matrixToScreen().inverseOrNull()?.let(onScreen::mappedBy)
    }

    private fun blurArea(): BlurArea {
        val clip = shapeClip()
        if (cutout() != null || drawsEdgeOver(clip)) return BlurArea.SnapshotOnly

        return when (clip) {
            is UnderlayClip.Bounds -> BlurArea.BehindWindow
            is UnderlayClip.Outlined -> blurAreaUnder(clip)
        }
    }

    private fun blurAreaUnder(clip: UnderlayClip.Outlined): BlurArea {
        val root = view.rootView
        val boundsInWindow = matrixToScreen().fromScreenTo(root).mapped(clip.size.toSize().toRect()).roundToIntRect()

        return BlurArea.underShape(clip.corners?.uniformPx, boundsInWindow, IntSize(root.width, root.height))
    }

    private fun matrixToHost(): Matrix? = windows.host?.let { matrixToScreen().fromScreenTo(it.decorView) }

    private fun onBackdropChange() {
        val wasShowingSnapshot = source == UnderlaySource.Snapshot

        report(backdrop.source)
        if (!wasShowingSnapshot && source == UnderlaySource.Snapshot) fader.fadeIn(view.context.animatorDurationScale())
        luminance?.measure()
        onRedraw()
    }

    private fun report(source: UnderlaySource) {
        if (source == this.source) return

        this.source = source
        onSourceChange(source)
    }
}
