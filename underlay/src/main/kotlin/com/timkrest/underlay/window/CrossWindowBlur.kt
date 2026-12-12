// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.os.Build
import android.view.WindowManager
import androidx.annotation.RequiresApi
import com.timkrest.underlay.backdrop.BlurArea
import com.timkrest.underlay.backdrop.SystemBlurBehind
import com.timkrest.underlay.backdrop.SystemBlurFactory
import java.util.function.Consumer

internal fun crossWindowBlurOrNull(overlay: OverlayWindow?, windowManager: WindowManager?): SystemBlurFactory? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || overlay == null || windowManager == null) return null

    return crossWindowBlur(overlay, windowManager)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun crossWindowBlur(overlay: OverlayWindow, windowManager: WindowManager): SystemBlurFactory =
    { onEnabledChange -> CrossWindowBlur(overlay, windowManager, onEnabledChange) }

@RequiresApi(Build.VERSION_CODES.S)
private class CrossWindowBlur(
    private val overlay: OverlayWindow,
    private val windowManager: WindowManager,
    onEnabledChange: () -> Unit,
) : SystemBlurBehind {

    private val listener = Consumer<Boolean> { if (!isReleased) onEnabledChange() }
    private val backgroundBlur = (overlay as? OverlayWindow.OfWindow)?.let { BackgroundBlur(it.window) }
    private var original: BlurBehind? = null
    private var isReleased = false

    init {
        windowManager.addCrossWindowBlurEnabledListener(listener)
    }

    override fun request(radiusPx: Int, area: BlurArea): Boolean {
        if (!windowManager.isCrossWindowBlurEnabled) return false

        return when (area) {
            BlurArea.BehindWindow -> {
                backgroundBlur?.withdraw()
                blurBehind(radiusPx)
            }
            is BlurArea.UnderWindow -> {
                withdrawBlurBehind()
                backgroundBlur?.request(radiusPx, area.cornerRadiusPx) == true
            }
            BlurArea.SnapshotOnly -> {
                withdraw()
                false
            }
        }
    }

    override fun withdraw() {
        withdrawBlurBehind()
        backgroundBlur?.withdraw()
    }

    private fun blurBehind(radiusPx: Int): Boolean {
        val wanted = BlurBehind.on(radiusPx)
        val current = overlay.blurBehind ?: BlurBehind.Off
        if (current == wanted) return true
        if (!overlay.setBlurBehind(wanted)) return false

        if (original == null) original = current
        return true
    }

    private fun withdrawBlurBehind() {
        val original = original ?: return
        this.original = null
        if (overlay.blurBehind != original) overlay.setBlurBehind(original)
    }

    override fun release() {
        isReleased = true
        windowManager.removeCrossWindowBlurEnabledListener(listener)
        withdraw()
    }
}
