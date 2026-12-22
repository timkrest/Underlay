// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Activity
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
import androidx.core.content.getSystemService
import com.timkrest.underlay.backdrop.BlurArea
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.backdrop.UnderlayBackdrop
import com.timkrest.underlay.blur.SnapshotBlur
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.HostSnapshot
import com.timkrest.underlay.snapshot.OriginInHost
import com.timkrest.underlay.window.DecorViewEvents
import com.timkrest.underlay.window.UnderlayWindows
import com.timkrest.underlay.window.WindowCapture
import com.timkrest.underlay.window.crossWindowBlurOrNull
import com.timkrest.underlay.window.liveHostOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.plus
import kotlin.math.roundToInt

internal class UnderlayController(
    private val blur: SnapshotBlur,
    scope: CoroutineScope,
    private val onSourceChange: (UnderlaySource) -> Unit,
    private val onRedraw: () -> Unit,
) {

    private class Bound(
        val view: View,
        val offsetInView: () -> Offset,
        val clip: () -> UnderlayClip?,
        val observedTree: ViewTreeObserver,
        val backdrop: UnderlayBackdrop,
        val windows: UnderlayWindows,
    )

    private val onMain = scope + Dispatchers.Main.immediate
    private val originInHost = OriginInHost()
    private val locationInWindow = IntArray(2)
    private val fader = SnapshotFader(onMain, onRedraw)
    private val beforeDraw = ViewTreeObserver.OnPreDrawListener {
        onBeforeDraw()
        true
    }
    private var bound: Bound? = null
    private var drawnOrigin: IntOffset? = null

    var source: UnderlaySource? = null
        private set

    val snapshot: HostImage? get() = bound?.backdrop?.image

    fun drawSnapshot(canvas: Canvas, area: Rect, clip: Path?, colorFilter: ColorFilter?, alpha: Int) {
        val backdrop = bound?.backdrop ?: return
        val origin = currentOrigin() ?: return
        val liveHost = backdrop.liveHostToDraw?.takeIf { canvas.isHardwareAccelerated }
        val fadedAlpha = (fader.alpha * alpha).roundToInt()

        drawnOrigin = origin
        if (liveHost != null) {
            liveHost.draw(canvas, area, clip, origin, backdrop.radius, colorFilter, fadedAlpha)
        } else {
            backdrop.image?.draw(canvas, area, clip, origin, colorFilter, fadedAlpha)
        }
    }

    fun bind(
        view: View,
        activity: Activity?,
        ownWindow: Window?,
        radius: BlurRadius,
        isLive: Boolean,
        offsetInView: () -> Offset = { Offset.Zero },
        clip: () -> UnderlayClip? = { null },
    ) {
        val windowManager = view.context.getSystemService<WindowManager>()
        val windows = UnderlayWindows.resolve(view, activity, windowManager, ownWindow)
        val host = windows.host
        val backdrop = UnderlayBackdrop(
            systemBlur = crossWindowBlurOrNull(windows.overlay, windowManager),
            snapshot = host?.let { { onChange -> HostSnapshot(WindowCapture(it, windows::mayShowHost), blur, onMain, onChange) } },
            liveHost = liveHostOrNull(host, view, windows::mayShowHost),
            hostEvents = host?.let {
                { onResize, onDraw -> DecorViewEvents(it.decorView, onResize, onDraw, ::recheckHost) }
            },
            onChange = ::onBackdropChange,
            onLiveHostDrawn = onRedraw,
        )
        val observedTree = view.viewTreeObserver.also { it.addOnPreDrawListener(beforeDraw) }

        val bound = Bound(view, offsetInView, clip, observedTree, backdrop, windows)
        this.bound = bound
        backdrop.start(radius, isLive, blurAreaOf(bound))
    }

    fun unbind() {
        bound?.let {
            val tree = it.observedTree.takeIf(ViewTreeObserver::isAlive) ?: it.view.viewTreeObserver
            tree.removeOnPreDrawListener(beforeDraw)
            it.backdrop.release()
        }
        bound = null
        drawnOrigin = null
        fader.stop()
    }

    fun release() {
        unbind()
        source = null
    }

    fun setRadius(radius: BlurRadius) {
        bound?.backdrop?.setRadius(radius)
    }

    fun setLive(isLive: Boolean) {
        bound?.backdrop?.setLive(isLive)
    }

    fun recapture() {
        bound?.backdrop?.recapture()
    }

    private fun recheckHost() {
        val bound = bound ?: return
        val backdrop = bound.backdrop
        backdrop.recheckLiveHost()
        if (backdrop.image != null && !bound.windows.mayShowHost()) backdrop.startOver()
    }

    private fun onBeforeDraw() {
        val bound = bound ?: return
        val backdrop = bound.backdrop
        backdrop.setArea(blurAreaOf(bound))
        backdrop.reassertSystemBlur()
        recheckHost()
        if (source == UnderlaySource.Snapshot && currentOrigin() != drawnOrigin) onRedraw()
    }

    private fun blurAreaOf(bound: Bound): BlurArea {
        val clip = bound.clip() ?: return BlurArea.BehindWindow
        val root = bound.view.rootView

        return BlurArea.underShape(clip.cornerRadiusPx, IntRect(topLeftInWindow(bound), clip.size), IntSize(root.width, root.height))
    }

    private fun topLeftInWindow(bound: Bound): IntOffset {
        val offset = bound.offsetInView()
        bound.view.getLocationInWindow(locationInWindow)

        return IntOffset(locationInWindow[0] + offset.x.roundToInt(), locationInWindow[1] + offset.y.roundToInt())
    }

    private fun currentOrigin(): IntOffset? {
        val bound = bound ?: return null
        val host = bound.windows.host ?: return null

        return originInHost.of(bound.view, host, bound.offsetInView())
    }

    private fun onBackdropChange() {
        val bound = bound ?: return
        val backdrop = bound.backdrop
        val wasShowingSnapshot = source == UnderlaySource.Snapshot

        report(backdrop.source)
        if (!wasShowingSnapshot && source == UnderlaySource.Snapshot) fader.fadeIn(bound.view.context.animatorDurationScale())
        onRedraw()
    }

    private fun report(source: UnderlaySource) {
        if (source == this.source) return

        this.source = source
        onSourceChange(source)
    }
}
