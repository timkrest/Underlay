// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
@file:JvmName("ViewUnderlays")

package com.timkrest.underlay

import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import androidx.annotation.ColorInt
import androidx.annotation.MainThread
import androidx.annotation.Px
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.Insets
import androidx.core.view.doOnPreDraw
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.border.borderLookOrNull
import com.timkrest.underlay.edge.edgeLookOrNull
import com.timkrest.underlay.window.matrixToScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

@MainThread
@JvmOverloads
public fun View.blurredUnderlay(
    @Px blurRadius: Float,
    @ColorInt tint: Int,
    @ColorInt fallback: Int,
    liveSnapshot: Boolean = false,
    onSourceChange: ViewUnderlay.OnSourceChangeListener? = null,
): ViewUnderlay {
    (getTag(R.id.underlay_view_underlay) as? ViewUnderlay)?.remove()

    return ViewUnderlay(this, blurRadius, tint, fallback, liveSnapshot, onSourceChange)
}

@MainThread
public class ViewUnderlay internal constructor(
    private val view: View,
    blurRadius: Float,
    tint: Int,
    fallback: Int,
    liveSnapshot: Boolean,
    private val onSourceChange: OnSourceChangeListener?,
) {

    public fun interface OnSourceChangeListener {
        public fun onSourceChange(source: UnderlaySource)
    }

    public fun interface OnLuminanceChangeListener {
        public fun onLuminanceChange(luminance: Float)
    }

    private sealed interface Attachment {

        data object Detached : Attachment

        class Bound(val scope: CoroutineScope, val controller: UnderlayController) : Attachment

        data object Removed : Attachment
    }

    private val previousBackground = view.background
    private val drawable = UnderlayDrawable(previousBackground, UnderlayLook(tint, fallback))
    private var look by drawable::look
    private var attachment: Attachment = Attachment.Detached
        set(value) {
            field = value
            drawable.controller = controller
        }
    private val controller: UnderlayController? get() = (attachment as? Attachment.Bound)?.controller

    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(attached: View) = bind()

        override fun onViewDetachedFromWindow(detached: View) = unbind()
    }
    private val owner = object : UnderlayOwner {

        override val look: UnderlayLook get() = drawable.look

        override val cutout: UnderlayCutout? get() = drawable.cutout

        override val size: IntSize get() = IntSize(view.width, view.height)

        override fun shapeClip(): UnderlayClip = drawable.clipFor(size, cutout = null)

        override fun matrixToScreen(): Matrix = view.matrixToScreen()

        override fun onSourceChange(source: UnderlaySource) {
            onSourceChange?.onSourceChange(source)
        }

        override fun onLuminanceChange(luminance: Float) {
            onLuminanceChange?.onLuminanceChange(luminance)
        }

        override fun redraw() = drawable.invalidateSelf()
    }
    private val beforeDraw = ViewTreeObserver.OnPreDrawListener {
        if (view.background !== drawable) remove()
        true
    }

    @get:Px
    public var blurRadius: Float = blurRadius
        set(@Px value) {
            field = value
            controller?.setRadius(BlurRadius.ofPx(value))
        }

    @get:ColorInt
    public var tint: Int
        get() = look.tint
        set(@ColorInt value) {
            look = look.copy(tint = value)
        }

    @get:ColorInt
    public var fallback: Int
        get() = look.fallback
        set(@ColorInt value) {
            look = look.copy(fallback = value)
        }

    public var liveSnapshot: Boolean = liveSnapshot
        set(value) {
            field = value
            controller?.setLive(value)
        }

    @get:Px
    public var cornerRadius: Float?
        get() = drawable.shape?.cornerRadiusPx
        set(@Px value) {
            drawable.shape = value?.let(::roundedRectangle)
        }

    public var noise: Float
        get() = look.noise
        set(value) {
            look = look.copy(noise = requireFraction("noise", value))
        }

    public var saturation: Float
        get() = look.saturation
        set(value) {
            look = look.copy(saturation = requireNotNegative("saturation", value))
        }

    public var progress: Float
        get() = look.progress.fraction
        set(value) {
            val progress = UnderlayProgress.of(value)
            look = look.copy(progress = progress)
            controller?.setProgress(progress)
        }

    public var overlayWindow: Window? = null
        set(value) {
            if (value === field) return
            field = value
            rebind()
        }

    public var onLuminanceChange: OnLuminanceChangeListener? = null
        set(value) {
            field = value
            controller?.setMeasured(value != null)
        }

    public val source: UnderlaySource? get() = controller?.source

    init {
        view.setTag(R.id.underlay_view_underlay, this)
        view.background = drawable
        view.addOnAttachStateChangeListener(attachListener)
        if (view.isAttachedToWindow) view.doOnPreDraw { bind() }
    }

    @JvmOverloads
    public fun setCutout(target: View?, @Px cornerRadius: Float = 0f) {
        val shape = roundedRectangle(cornerRadius)
        drawable.cutout = target?.let { UnderlayCutout(shape).apply { add(ViewCutoutTarget(it)) } }
    }

    @JvmOverloads
    public fun setEdge(@Px width: Float, @Px refraction: Float, @Px blurRadius: Float, dispersion: Float = 0f) {
        val edge = edgeLookOrNull(
            widthPx = requireNotNegative("width", width),
            refractionPx = requireNotNegative("refraction", refraction),
            blurRadiusPx = requireNotNegative("blurRadius", blurRadius),
            dispersion = requireFraction("dispersion", dispersion),
        )
        look = look.copy(edge = edge)
    }

    public fun removeEdge() {
        look = look.copy(edge = null)
    }

    public fun setBorder(@Px width: Float, brightening: Float) {
        val border = borderLookOrNull(
            widthPx = requireNotNegative("width", width),
            brightening = requireFraction("brightening", brightening),
        )
        look = look.copy(border = border)
    }

    public fun removeBorder() {
        look = look.copy(border = null)
    }

    public fun refresh() {
        controller?.recapture()
    }

    public fun remove() {
        if (attachment == Attachment.Removed) return

        view.removeOnAttachStateChangeListener(attachListener)
        unbind()
        attachment = Attachment.Removed
        if (view.getTag(R.id.underlay_view_underlay) === this) view.setTag(R.id.underlay_view_underlay, null)
        if (view.background === drawable) view.replaceBackgroundKeepingPadding(previousBackground)
    }

    private fun bind() {
        if (attachment != Attachment.Detached || !view.isAttachedToWindow) return
        if (view.background !== drawable) return remove()

        val scope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)
        val controller = UnderlayController(view, overlayWindow, scope, owner)
        attachment = Attachment.Bound(scope, controller)
        view.viewTreeObserver.addOnPreDrawListener(beforeDraw)
        controller.start(BlurRadius.ofPx(blurRadius), liveSnapshot, look.progress)
        controller.setMeasured(onLuminanceChange != null)
    }

    private fun rebind() {
        if (attachment !is Attachment.Bound) return

        unbind()
        bind()
    }

    private fun unbind() {
        val bound = attachment as? Attachment.Bound ?: return
        attachment = Attachment.Detached

        view.viewTreeObserver.removeOnPreDrawListener(beforeDraw)
        bound.controller.release()
        bound.scope.cancel()
    }
}

private fun roundedRectangle(cornerRadius: Float) = RoundedRectangle(requireNotNegative("cornerRadius", cornerRadius))

private fun View.replaceBackgroundKeepingPadding(replacement: Drawable?) {
    val padding = paddingInsets()
    val isRelative = isPaddingRelative

    background = replacement
    if (paddingInsets() == padding) return

    setPadding(0, 0, 0, 0)
    val scrollbars = paddingInsets()
    val own = Insets.subtract(padding, scrollbars)
    when {
        !isRelative -> setPadding(own.left, own.top, own.right, own.bottom)
        layoutDirection == View.LAYOUT_DIRECTION_RTL -> setPaddingRelative(own.right, own.top, own.left, own.bottom)
        else -> setPaddingRelative(own.left, own.top, own.right, own.bottom)
    }
}

private fun View.paddingInsets(): Insets = Insets.of(paddingLeft, paddingTop, paddingRight, paddingBottom)
