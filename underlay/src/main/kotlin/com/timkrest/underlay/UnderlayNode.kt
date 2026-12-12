// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Rect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.node.requireView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.blur.SnapshotBlur
import com.timkrest.underlay.window.findActivity
import kotlin.math.roundToInt

internal class UnderlayNode(
    private var blurRadius: Dp,
    private var tint: Color,
    private var fallback: Color,
    private var liveSnapshot: Boolean,
    private var state: UnderlayState?,
    private var shape: Shape?,
    private var noise: Float,
    private var onSourceChange: ((UnderlaySource) -> Unit)?,
) : Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode,
    ObserverModifierNode {

    private val painter = UnderlayPainter()
    private val bounds = Rect()
    private var controller: UnderlayController? = null
    private var activity: Activity? = null
    private var configuration: Configuration? = null
    private var refreshes = 0
    private var clip: UnderlayClip? = null
    private var clipKey: ClipKey? = null

    override fun onAttach() {
        controller = UnderlayController(
            blur = SnapshotBlur.bestAvailable { requireGraphicsContext() },
            scope = coroutineScope,
            onSourceChange = ::onSourceReported,
            onRedraw = ::redraw,
        )
        readHostContext()
        bindWindows()
    }

    override fun onDetach() {
        controller?.release()
        controller = null
        state?.withdraw(this)
        activity = null
        configuration = null
    }

    override fun onObservedReadsChanged() {
        val previousActivity = activity
        val previousConfiguration = configuration
        val previousRefreshes = refreshes
        readHostContext()

        when {
            activity !== previousActivity -> {
                controller?.unbind()
                bindWindows()
            }
            configuration != previousConfiguration || refreshes != previousRefreshes -> controller?.recapture()
        }
    }

    override fun onDensityChange() {
        controller?.setRadius(blurRadiusInPx())
    }

    fun update(
        blurRadius: Dp,
        tint: Color,
        fallback: Color,
        liveSnapshot: Boolean,
        state: UnderlayState?,
        shape: Shape?,
        noise: Float,
        onSourceChange: ((UnderlaySource) -> Unit)?,
    ) {
        val isRadiusNew = this.blurRadius != blurRadius
        val isLivenessNew = this.liveSnapshot != liveSnapshot
        val previousState = this.state
        val isStateNew = previousState !== state
        val isRepaintNeeded = this.tint != tint || this.fallback != fallback || this.shape != shape || this.noise != noise

        this.blurRadius = blurRadius
        this.tint = tint
        this.fallback = fallback
        this.liveSnapshot = liveSnapshot
        this.state = state
        this.shape = shape
        this.noise = noise
        this.onSourceChange = onSourceChange
        if (!isAttached) return

        if (isRadiusNew) controller?.setRadius(blurRadiusInPx())
        if (isLivenessNew) controller?.setLive(liveSnapshot)
        if (isStateNew) {
            previousState?.withdraw(this)
            state?.report(this, controller?.source)
            readHostContext()
        }
        if (isRepaintNeeded) invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        bounds.set(0, 0, size.width.roundToInt(), size.height.roundToInt())
        val clip = clipFor(IntSize(bounds.width(), bounds.height()))
        painter.draw(drawContext.canvas.nativeCanvas, bounds, controller, tint.toArgb(), fallback.toArgb(), clip?.path, noise)
        drawContent()
    }

    private fun bindWindows() {
        controller?.bind(
            view = requireView(),
            activity = activity,
            ownWindow = null,
            radius = blurRadiusInPx(),
            isLive = liveSnapshot,
            offsetInView = { requireLayoutCoordinates().positionInRoot() },
            clip = { clipFor(requireLayoutCoordinates().size) },
        )
    }

    private fun clipFor(size: IntSize): UnderlayClip? {
        val shape = shape ?: return null
        val key = ClipKey(shape, size, requireDensity(), requireLayoutDirection())
        if (key == clipKey) return clip

        clipKey = key
        return UnderlayClip.of(shape, size, key.layoutDirection, key.density).also { clip = it }
    }

    private data class ClipKey(val shape: Shape, val size: IntSize, val density: Density, val layoutDirection: LayoutDirection)

    private fun readHostContext() {
        observeReads {
            activity = currentValueOf(LocalContext).findActivity()
            configuration = currentValueOf(LocalConfiguration)
            refreshes = state?.refreshes ?: 0
        }
    }

    private fun blurRadiusInPx(): BlurRadius = BlurRadius.ofPx(with(requireDensity()) { blurRadius.toPx() })

    private fun onSourceReported(source: UnderlaySource) {
        if (!isAttached) return

        state?.report(this, source)
        onSourceChange?.invoke(source)
    }

    private fun redraw() {
        if (isAttached) invalidateDraw()
    }
}
