// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withScale

internal fun Bitmap.paintUntouchedByForceDark(): Paint = Paint(Paint.FILTER_BITMAP_FLAG).also {
    it.shader = BitmapShader(this, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
}

internal fun Bitmap.averagedInPairs(width: Int, height: Int): Bitmap = createBitmap(width, height).also { averaged ->
    Canvas(averaged).withScale(0.5f, 0.5f) { drawPaint(paintUntouchedByForceDark()) }
}
