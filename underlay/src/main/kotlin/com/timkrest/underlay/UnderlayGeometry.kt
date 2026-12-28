// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Matrix
import android.graphics.Rect
import android.view.View
import android.view.Window
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.toSize
import com.timkrest.underlay.backdrop.BlurArea
import com.timkrest.underlay.window.fromScreenTo
import com.timkrest.underlay.window.inverseOrNull
import com.timkrest.underlay.window.mapped
import com.timkrest.underlay.window.mappedOut

internal class UnderlayGeometry(private val view: View, private val host: Window?, private val owner: UnderlayOwner) {

    fun matrixToHost(): Matrix? = host?.let { owner.matrixToScreen().fromScreenTo(it.decorView) }

    fun areaInHost(): Rect? = matrixToHost()?.mappedOut(Rect(0, 0, owner.size.width, owner.size.height))

    fun cutout(): CutoutPlacement? {
        val onScreen = owner.cutout?.placementOnScreen() ?: return null
        return owner.matrixToScreen().inverseOrNull()?.let(onScreen::mappedBy)
    }

    fun blurAreaUnder(clip: UnderlayClip): BlurArea = when (clip) {
        is UnderlayClip.Bounds -> BlurArea.BehindWindow
        is UnderlayClip.Outlined -> blurAreaUnder(clip)
    }

    private fun blurAreaUnder(clip: UnderlayClip.Outlined): BlurArea {
        val root = view.rootView
        val boundsInWindow = owner.matrixToScreen().fromScreenTo(root).mapped(clip.size.toSize().toRect()).roundToIntRect()

        return BlurArea.underShape(clip.corners?.uniformPx, boundsInWindow, IntSize(root.width, root.height))
    }
}
