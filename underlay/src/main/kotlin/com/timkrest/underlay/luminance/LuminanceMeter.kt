// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.luminance

import android.graphics.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.timkrest.underlay.UnderlayLook
import com.timkrest.underlay.UnderlaySource
import com.timkrest.underlay.showsHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MEASURE_INTERVAL_MILLIS = 500L

internal class LuminanceMeter(
    scope: CoroutineScope,
    private val source: () -> UnderlaySource?,
    private val look: () -> UnderlayLook,
    private val areaInHost: () -> Rect?,
    private val hostPixels: suspend () -> ImageBitmap?,
    private val onChange: (Float) -> Unit,
) {

    private val measurements = Throttled(scope, MEASURE_INTERVAL_MILLIS, ::measureHost)
    private var measuredArea: Rect? = null
    private var hostColor: Color? = null
    private var reported: Float? = null

    fun measure() {
        if (source()?.showsHost == true) measurements.request()
    }

    fun catchUp() {
        if (areaInHost() != measuredArea) measure()
        report()
    }

    fun cancel() = measurements.cancel()

    private suspend fun measureHost() {
        val area = areaInHost()
        measuredArea = area
        hostColor = if (area == null) null else colorUnder(area)
        report()
    }

    private suspend fun colorUnder(area: Rect): Color? {
        val pixels = hostPixels() ?: return null
        return withContext(Dispatchers.Default) { pixels.averageColorUnder(area) }
    }

    private fun report() {
        val luminance = source()?.let { look().luminanceOver(it, hostColor) } ?: return
        if (luminance == reported) return

        reported = luminance
        onChange(luminance)
    }
}
