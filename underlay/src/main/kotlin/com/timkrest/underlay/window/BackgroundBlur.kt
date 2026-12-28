// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Window
import androidx.annotation.RequiresApi

@RequiresApi(Build.VERSION_CODES.S)
internal class BackgroundBlur(private val window: Window) {

    private class Swap(val installed: GradientDrawable, val replaced: Drawable?)

    private val isTranslucent = window.isTranslucent
    private var swap: Swap? = null

    fun request(radiusPx: Int, cornerRadiusPx: Float): Boolean {
        if (!isTranslucent) return false

        val background = swap?.installed?.takeIf { it === window.decorView.background } ?: install()
        if (background.cornerRadius != cornerRadiusPx) background.cornerRadius = cornerRadiusPx
        window.setBackgroundBlurRadius(radiusPx)
        return true
    }

    fun withdraw() {
        val swap = swap ?: return
        this.swap = null

        window.setBackgroundBlurRadius(0)
        if (window.decorView.background === swap.installed) window.setBackgroundDrawable(swap.replaced)
    }

    private fun install(): GradientDrawable {
        val transparent = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
        swap = Swap(installed = transparent, replaced = window.decorView.background)
        window.setBackgroundDrawable(transparent)
        return transparent
    }
}
