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

    private val isTranslucent = window.isTranslucent
    private var installed: GradientDrawable? = null
    private var replaced: Drawable? = null

    fun request(radiusPx: Int, cornerRadiusPx: Float): Boolean {
        if (!isTranslucent) return false

        val background = installed?.takeIf { it === window.decorView.background } ?: install()
        if (background.cornerRadius != cornerRadiusPx) background.cornerRadius = cornerRadiusPx
        window.setBackgroundBlurRadius(radiusPx)
        return true
    }

    fun withdraw() {
        val installed = installed ?: return
        this.installed = null

        window.setBackgroundBlurRadius(0)
        if (window.decorView.background === installed) window.setBackgroundDrawable(replaced)
        replaced = null
    }

    private fun install(): GradientDrawable {
        replaced = window.decorView.background
        val transparent = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
        installed = transparent
        window.setBackgroundDrawable(transparent)
        return transparent
    }
}
