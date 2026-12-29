// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Canvas
import android.graphics.Matrix
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.core.content.getSystemService
import androidx.core.graphics.withClip
import androidx.core.graphics.withMatrix
import com.timkrest.underlay.backdrop.BlurArea
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.backdrop.UnderlayBackdrop
import com.timkrest.underlay.blur.bestSnapshotBlurFor
import com.timkrest.underlay.edge.RoundedEdge
import com.timkrest.underlay.edge.edgeLensOrNull
import com.timkrest.underlay.luminance.LuminanceMeter
import com.timkrest.underlay.snapshot.GpuHostImage
import com.timkrest.underlay.snapshot.HostColors
import com.timkrest.underlay.snapshot.HostEffect
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.HostSnapshot
import com.timkrest.underlay.window.DecorViewEvents
import com.timkrest.underlay.window.NextFrame
import com.timkrest.underlay.window.UnderlayWindows
import com.timkrest.underlay.window.WindowCapture
import com.timkrest.underlay.window.crossWindowBlurOrNull
import com.timkrest.underlay.window.inverseOrNull
import com.timkrest.underlay.window.isBlurReduced
import com.timkrest.underlay.window.isDrawnOnTheGpu
import com.timkrest.underlay.window.liveHostOrNull
import com.timkrest.underlay.window.mappedOut
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.plus
import kotlin.math.roundToInt

internal class UnderlayController(
    private val view: View,
    ownWindow: Window?,
    scope: CoroutineScope,
    private val owner: UnderlayOwner,
) {

    private val onMain = scope + Dispatchers.Main.immediate
    private val fader = SnapshotFader(onMain, owner::redraw)
    private val windowManager = view.context.getSystemService<WindowManager>()
    private val windows = UnderlayWindows.resolve(view, windowManager, ownWindow)
    private val geometry = UnderlayGeometry(view, windows.host, owner)
    private val liveRedraw = NextFrame(owner::redraw)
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

    fun prepareSnapshot(canvas: Canvas, alpha: Int): Int {
        val imageAlpha = (fader.alpha * progress.snapshotOpacity(radius) * alpha).roundToInt()
        return if (imageAlpha > 0 && image?.prepareFor(canvas) == true) imageAlpha else 0
    }

    fun drawSnapshot(canvas: Canvas, clip: UnderlayClip, colors: HostColors, imageAlpha: Int) {
        val image = image ?: return
        val toHost = geometry.matrixToHost() ?: return

        redrawnMatrix = toHost
        val fromHost = toHost.inverseOrNull() ?: return
        if (imageAlpha == 0) return

        val areaInHost = toHost.mappedOut(clip.bounds)
        canvas.withClip(clip.bounds) {
            if (clip is UnderlayClip.Outlined) clipPath(clip.path)
            withMatrix(fromHost) { image.draw(this, areaInHost, colors, imageAlpha) }
            val edge = edgeOver(clip)
            if (edge != null && isHardwareAccelerated && image is GpuHostImage) {
                edgeLens?.draw(this, edge, progress.alphaOf(imageAlpha)) { sigma ->
                    concat(fromHost)
                    image.drawForTheEdge(this, areaInHost, HostEffect(sigma, colors))
                }
            }
        }
    }

    fun cutoutToDraw(): CutoutPlacement? = geometry.cutout().also { redrawnCutout = it }

    fun setRadius(radius: BlurRadius) {
        this.radius = radius
        backdrop.setRadius(progress.radiusOf(radius))
    }

    fun setProgress(progress: UnderlayProgress) {
        if (progress == this.progress) return

        this.progress = progress
        backdrop.setRadius(progress.radiusOf(radius))
        owner.redraw()
    }

    fun setLive(isLive: Boolean) = backdrop.setLive(isLive)

    fun setMeasured(isMeasured: Boolean) {
        luminance?.cancel()
        luminance = if (isMeasured) LuminanceMeter(onMain, owner, geometry, ::source, backdrop::hostPixels) else null
        backdrop.setMeasured(isMeasured)
        luminance?.catchUp()
    }

    fun recapture() = backdrop.recapture()

    private fun edgeOver(clip: UnderlayClip): RoundedEdge? {
        val look = owner.look.edge ?: return null
        val corners = clip.corners ?: return null
        if (edgeLens == null || !view.isDrawnOnTheGpu()) return null

        return RoundedEdge(clip.size, corners, progress.edgeOf(look))
    }

    private fun mayBlurHost(): Boolean = windows.mayShowHost() && !view.context.isBlurReduced()

    private fun recheckHost() {
        backdrop.recheckHost()
        if (owner.cutout != null) cutoutCheckAfterLayoutInDraw.request()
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
        val matrix = geometry.matrixToHost()
        if (matrix == redrawnMatrix) return

        redrawnMatrix = matrix
        owner.redraw()
    }

    private fun redrawIfCutoutMoved() {
        val cutout = geometry.cutout()
        if (cutout == redrawnCutout) return

        redrawnCutout = cutout
        owner.redraw()
    }

    private fun blurArea(): BlurArea {
        if (owner.cutout != null) return BlurArea.SnapshotOnly

        val clip = owner.shapeClip()
        return if (edgeOver(clip) != null) BlurArea.SnapshotOnly else geometry.blurAreaUnder(clip)
    }

    private fun onBackdropChange() {
        val wasShowingSnapshot = source == UnderlaySource.Snapshot

        report(backdrop.source)
        if (!wasShowingSnapshot && source == UnderlaySource.Snapshot) fader.fadeIn(view.context.animatorDurationScale())
        luminance?.measure()
        owner.redraw()
    }

    private fun report(source: UnderlaySource) {
        if (source == this.source) return

        this.source = source
        owner.onSourceChange(source)
    }
}
