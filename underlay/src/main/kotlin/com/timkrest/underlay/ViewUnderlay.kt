// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
@file:JvmName("ViewUnderlays")

package com.timkrest.underlay

import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import androidx.annotation.ColorInt
import androidx.annotation.MainThread
import androidx.annotation.Px
import androidx.compose.ui.platform.AndroidUiDispatcher
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.blur.SnapshotBlur
import com.timkrest.underlay.window.findActivity
import com.timkrest.underlay.window.sharedGraphicsContext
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
    onSourceChange: OnSourceChangeListener?,
) {

    public fun interface OnSourceChangeListener {
        public fun onSourceChange(source: UnderlaySource)
    }

    private class Binding(val scope: CoroutineScope, val controller: UnderlayController)

    private val previousBackground = view.background
    private val drawable = UnderlayDrawable(previousBackground, tint, fallback)
    private var binding: Binding? = null
    private var isRemoved = false

    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(attached: View) = bind()

        override fun onViewDetachedFromWindow(detached: View) = unbind()
    }
    private val beforeDraw = ViewTreeObserver.OnPreDrawListener {
        if (view.background !== drawable) remove()
        true
    }

    @get:Px
    public var blurRadius: Float = blurRadius
        set(@Px value) {
            field = value
            binding?.controller?.setRadius(BlurRadius.ofPx(value))
        }

    @get:ColorInt
    public var tint: Int
        get() = drawable.tintColor
        set(@ColorInt value) {
            drawable.tintColor = value
        }

    @get:ColorInt
    public var fallback: Int
        get() = drawable.fallbackColor
        set(@ColorInt value) {
            drawable.fallbackColor = value
        }

    public var liveSnapshot: Boolean = liveSnapshot
        set(value) {
            field = value
            binding?.controller?.setLive(value)
        }

    @get:Px
    public var cornerRadius: Float?
        get() = drawable.cornerRadius
        set(@Px value) {
            val isRadius = value == null || (value.isFinite() && value >= 0f)
            require(isRadius) { "cornerRadius must be null or finite and not negative, got $value" }
            drawable.cornerRadius = value
        }

    public var noise: Float
        get() = drawable.noise
        set(value) {
            drawable.noise = requireNoise(value)
        }

    public var overlayWindow: Window? = null
        set(value) {
            if (value === field) return
            field = value
            rebind()
        }

    public var onSourceChange: OnSourceChangeListener? = onSourceChange

    public val source: UnderlaySource? get() = binding?.controller?.source

    init {
        view.setTag(R.id.underlay_view_underlay, this)
        view.background = drawable
        view.addOnAttachStateChangeListener(attachListener)
        if (view.isAttachedToWindow) view.post(::bind)
    }

    public fun refresh() {
        binding?.controller?.recapture()
    }

    public fun remove() {
        if (isRemoved) return
        isRemoved = true

        view.removeOnAttachStateChangeListener(attachListener)
        unbind()
        if (view.getTag(R.id.underlay_view_underlay) === this) view.setTag(R.id.underlay_view_underlay, null)
        if (view.background === drawable) view.background = previousBackground
    }

    private fun bind() {
        if (isRemoved || binding != null || !view.isAttachedToWindow) return

        val scope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)
        val controller = UnderlayController(
            blur = SnapshotBlur.bestAvailable { view.sharedGraphicsContext() },
            scope = scope,
            onSourceChange = ::onSourceReported,
            onRedraw = drawable::invalidateSelf,
        )
        binding = Binding(scope, controller)
        drawable.controller = controller
        view.viewTreeObserver.addOnPreDrawListener(beforeDraw)
        controller.bind(
            view = view,
            activity = view.context.findActivity(),
            ownWindow = overlayWindow,
            radius = BlurRadius.ofPx(blurRadius),
            isLive = liveSnapshot,
            clip = { drawable.clip },
        )
    }

    private fun rebind() {
        if (binding == null) return

        unbind()
        bind()
    }

    private fun unbind() {
        val binding = binding ?: return
        this.binding = null

        view.viewTreeObserver.removeOnPreDrawListener(beforeDraw)
        drawable.controller = null
        binding.controller.release()
        binding.scope.cancel()
    }

    private fun onSourceReported(source: UnderlaySource) {
        onSourceChange?.onSourceChange(source)
    }
}
