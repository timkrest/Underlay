// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Shader
import com.timkrest.underlay.blur.OPAQUE
import com.timkrest.underlay.blur.argb
import kotlin.random.Random

private const val GRAIN_TILE_PX = 64
private const val GRAIN_SEED = 0x6A1F
private val NOISE_RANGE = 0f..1f

internal fun requireNoise(noise: Float): Float {
    require(noise in NOISE_RANGE) { "noise must be within $NOISE_RANGE, got $noise" }
    return noise
}

internal object Grain {

    private val tile: Bitmap by lazy {
        val random = Random(GRAIN_SEED)
        val pixels = IntArray(GRAIN_TILE_PX * GRAIN_TILE_PX) {
            val gray = random.nextInt(OPAQUE + 1)
            argb(OPAQUE, gray, gray, gray)
        }
        Bitmap.createBitmap(pixels, GRAIN_TILE_PX, GRAIN_TILE_PX, Bitmap.Config.ARGB_8888)
    }

    fun paint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
}
