// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import android.os.Build
import android.view.View
import androidx.compose.ui.graphics.ImageBitmap
import com.timkrest.underlay.snapshot.HostImage

internal interface SnapshotBlur {

    suspend fun blur(capture: ImageBitmap, sigma: Float): HostImage

    fun clearCache()

    companion object {

        fun bestFor(overlay: View): SnapshotBlur {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !overlay.isHardwareAccelerated) return BoxBlurOnCpu()

            return BlurOnGpu()
        }
    }
}
