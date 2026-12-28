// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.content.res.Configuration
import android.graphics.Matrix
import android.view.View
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.nativeCanvas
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
import androidx.compose.ui.unit.IntSize
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.window.matrixToScreen
import kotlin.math.roundToInt

internal class UnderlayNode(private var element: UnderlayElement) :
    Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode,
    ObserverModifierNode {

    private val painter = UnderlayPainter()
    private var ownerView: View? = null
    private val ownerAttachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(attached: View) {
            followObservedState()
            bind(attached)
        }

        override fun onViewDetachedFromWindow(detached: View) = unbind()
    }
    private var controller: UnderlayController? = null
    private var configuration: Configuration? = null
    private var refreshes = 0
    private var progress = UnderlayProgress.Complete
    private val clips = UnderlayClipCache()
    private val owner = object : UnderlayOwner {

        override val look: UnderlayLook get() = element.style.lookAt(progress, requireDensity())

        override val cutout: UnderlayCutout? get() = element.style.cutout

        override val size: IntSize get() = requireLayoutCoordinates().size

        override fun shapeClip(): UnderlayClip = clipFor(size, cutout = null)

        override fun matrixToScreen(): Matrix = requireLayoutCoordinates().matrixToScreen(requireView())

        override fun onSourceChange(source: UnderlaySource) {
            if (!isAttached) return

            element.state?.report(this@UnderlayNode, source)
            element.onSourceChange?.invoke(source)
        }

        override fun onLuminanceChange(luminance: Float) {
            if (isAttached) element.onLuminanceChange?.invoke(luminance)
        }

        override fun redraw() {
            if (isAttached) invalidateDraw()
        }
    }

    override val shouldAutoInvalidate: Boolean get() = false

    override fun onAttach() {
        followObservedState()
        val view = requireView()
        ownerView = view
        view.addOnAttachStateChangeListener(ownerAttachListener)
        if (view.isAttachedToWindow) bind(view)
    }

    override fun onDetach() {
        ownerView?.removeOnAttachStateChangeListener(ownerAttachListener)
        ownerView = null
        unbind()
        configuration = null
    }

    override fun onObservedReadsChanged() = followObservedState()

    override fun onDensityChange() {
        controller?.setRadius(blurRadiusInPx())
    }

    fun update(element: UnderlayElement) {
        val previous = this.element
        this.element = element
        if (!isAttached) return

        if (previous.blurRadius != element.blurRadius) controller?.setRadius(blurRadiusInPx())
        if (previous.liveSnapshot != element.liveSnapshot) controller?.setLive(element.liveSnapshot)
        if (previous.isMeasured != element.isMeasured) controller?.setMeasured(element.isMeasured)
        if (previous.state !== element.state) {
            previous.state?.withdraw(this)
            controller?.source?.let { source -> element.state?.report(this, source) }
            refreshes = element.refreshes
        }
        if (previous.state !== element.state || previous.progress !== element.progress) followObservedState()
        if (previous.style != element.style) invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val clip = clipFor(IntSize(size.width.roundToInt(), size.height.roundToInt()), controller?.cutoutToDraw())
        painter.draw(drawContext.canvas.nativeCanvas, controller, owner.look, clip)
        drawContent()
    }

    private fun bind(view: View) {
        if (controller != null) return

        val controller = UnderlayController(view, ownWindow = null, coroutineScope, owner)
        this.controller = controller
        controller.start(blurRadiusInPx(), element.liveSnapshot, progress)
        controller.setMeasured(element.isMeasured)
    }

    private fun unbind() {
        controller?.release()
        controller = null
        element.state?.withdraw(this)
    }

    private fun clipFor(size: IntSize, cutout: CutoutPlacement?): UnderlayClip =
        clips.clipFor(element.style.shape, ShapeFrame(size, requireDensity(), requireLayoutDirection()), cutout)

    private fun followObservedState() {
        val previousConfiguration = configuration
        val previousRefreshes = refreshes
        observeReads {
            configuration = currentValueOf(LocalConfiguration)
            refreshes = element.refreshes
            progress = element.progress?.let { UnderlayProgress.of(it()) } ?: UnderlayProgress.Complete
        }

        controller?.setProgress(progress)
        if (configuration != previousConfiguration || refreshes != previousRefreshes) controller?.recapture()
    }

    private fun blurRadiusInPx(): BlurRadius = BlurRadius.ofPx(with(requireDensity()) { element.blurRadius.toPx() })
}
