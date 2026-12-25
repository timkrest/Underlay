// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.content.res.Configuration
import android.graphics.Rect
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.node.requireView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.timkrest.underlay.backdrop.BlurRadius
import kotlin.math.roundToInt

internal class UnderlayNode(private var element: UnderlayElement) :
    Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode,
    ObserverModifierNode {

    private val painter = UnderlayPainter()
    private val bounds = Rect()
    private var controller: UnderlayController? = null
    private var configuration: Configuration? = null
    private var refreshes = 0
    private var clip: UnderlayClip? = null
    private var clipKey: ClipKey? = null

    override val shouldAutoInvalidate: Boolean get() = false

    override fun onAttach() {
        readRecaptureTriggers()
        bind()
    }

    override fun onDetach() {
        controller?.release()
        controller = null
        element.state?.withdraw(this)
        configuration = null
    }

    override fun onObservedReadsChanged() {
        val previousConfiguration = configuration
        val previousRefreshes = refreshes
        readRecaptureTriggers()

        if (configuration != previousConfiguration || refreshes != previousRefreshes) controller?.recapture()
    }

    override fun onDensityChange() {
        controller?.setRadius(blurRadiusInPx())
    }

    fun update(element: UnderlayElement) {
        val previous = this.element
        this.element = element
        if (!isAttached) return

        if (previous.blurRadius != element.blurRadius) controller?.setRadius(blurRadiusInPx())
        if (previous.liveSnapshot != element.liveSnapshot) controller?.setLive(element.liveSnapshot)
        if (previous.state !== element.state) {
            previous.state?.withdraw(this)
            element.state?.report(this, controller?.source)
            readRecaptureTriggers()
        }
        if (!element.paintsLike(previous)) invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        bounds.set(0, 0, size.width.roundToInt(), size.height.roundToInt())
        val clip = clipFor(IntSize(bounds.width(), bounds.height()))
        painter.draw(
            drawContext.canvas.nativeCanvas,
            bounds,
            controller,
            element.tint.toArgb(),
            element.fallback.toArgb(),
            clip?.path,
            element.noise,
        )
        drawContent()
    }

    private fun bind() {
        val controller = UnderlayController(
            view = requireView(),
            ownWindow = null,
            scope = coroutineScope,
            offsetInView = { requireLayoutCoordinates().positionInRoot() },
            clip = { clipFor(requireLayoutCoordinates().size) },
            onSourceChange = ::onSourceReported,
            onRedraw = ::redraw,
        )
        this.controller = controller
        controller.start(blurRadiusInPx(), element.liveSnapshot)
    }

    private fun clipFor(size: IntSize): UnderlayClip? {
        val shape = element.shape ?: return null
        val key = ClipKey(shape, size, requireDensity(), requireLayoutDirection())
        if (key == clipKey) return clip

        clipKey = key
        return UnderlayClip.of(shape, size, key.layoutDirection, key.density).also { clip = it }
    }

    private data class ClipKey(val shape: Shape, val size: IntSize, val density: Density, val layoutDirection: LayoutDirection)

    private fun readRecaptureTriggers() {
        observeReads {
            configuration = currentValueOf(LocalConfiguration)
            refreshes = element.state?.refreshes ?: 0
        }
    }

    private fun blurRadiusInPx(): BlurRadius = BlurRadius.ofPx(with(requireDensity()) { element.blurRadius.toPx() })

    private fun onSourceReported(source: UnderlaySource) {
        if (!isAttached) return

        element.state?.report(this, source)
        element.onSourceChange?.invoke(source)
    }

    private fun redraw() {
        if (isAttached) invalidateDraw()
    }
}
