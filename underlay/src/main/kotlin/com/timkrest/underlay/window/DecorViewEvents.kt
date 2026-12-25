// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.WebView
import androidx.compose.ui.unit.IntSize
import androidx.core.view.isVisible
import com.timkrest.underlay.backdrop.HostWindowEvents

internal class DecorViewEvents(
    private val decorView: View,
    private val onResize: () -> Unit,
    onDraw: () -> Unit,
    onPreDraw: () -> Unit,
) : HostWindowEvents {

    private var size = IntSize(decorView.width, decorView.height)
    private var isFollowingDraws = false
    private var isContentScanStale = true
    private var showedExternalContentAtLastScan = false

    private val layoutListener = View.OnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
        onLayout(IntSize(right - left, bottom - top))
    }
    private val drawListener = ViewTreeObserver.OnDrawListener { onDraw() }
    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        isContentScanStale = true
        onPreDraw()
        true
    }

    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(attached: View) = joinWindowTree()

        override fun onViewDetachedFromWindow(detached: View) = leaveWindowTree()
    }

    init {
        decorView.addOnLayoutChangeListener(layoutListener)
        decorView.addOnAttachStateChangeListener(attachListener)
        if (decorView.isAttachedToWindow) joinWindowTree()
    }

    override val showsExternalContent: Boolean
        get() {
            if (isContentScanStale) {
                showedExternalContentAtLastScan = decorView.containsExternalContent()
                isContentScanStale = false
            }
            return showedExternalContentAtLastScan
        }

    override fun followDraws(isFollowing: Boolean) {
        if (isFollowing == isFollowingDraws) return

        isFollowingDraws = isFollowing
        if (!decorView.isAttachedToWindow) return

        val tree = decorView.viewTreeObserver
        if (isFollowing) tree.addOnDrawListener(drawListener) else tree.removeOnDrawListener(drawListener)
    }

    override fun release() {
        decorView.removeOnLayoutChangeListener(layoutListener)
        decorView.removeOnAttachStateChangeListener(attachListener)
        if (decorView.isAttachedToWindow) leaveWindowTree()
    }

    private fun joinWindowTree() {
        val tree = decorView.viewTreeObserver
        tree.addOnPreDrawListener(preDrawListener)
        if (isFollowingDraws) tree.addOnDrawListener(drawListener)
    }

    private fun leaveWindowTree() {
        val tree = decorView.viewTreeObserver
        tree.removeOnPreDrawListener(preDrawListener)
        if (isFollowingDraws) tree.removeOnDrawListener(drawListener)
    }

    private fun onLayout(newSize: IntSize) {
        if (newSize == size) return

        size = newSize
        onResize()
    }
}

private fun View.containsExternalContent(): Boolean = when {
    !isDrawnByItsParent -> false
    this is SurfaceView || this is TextureView || this is WebView -> true
    this is ViewGroup -> anyChildContainsExternalContent()
    else -> false
}

private val View.isDrawnByItsParent: Boolean get() = isVisible || animation != null

private fun ViewGroup.anyChildContainsExternalContent(): Boolean {
    for (index in 0 until childCount) {
        if (getChildAt(index).containsExternalContent()) return true
    }
    return false
}
