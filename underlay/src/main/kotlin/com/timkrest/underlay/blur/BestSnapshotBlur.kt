// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import android.os.Build
import android.view.View
import com.timkrest.underlay.snapshot.SnapshotBlur
import com.timkrest.underlay.window.isDrawnOnTheGpu

internal fun bestSnapshotBlurFor(overlay: View): SnapshotBlur {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !overlay.isDrawnOnTheGpu()) return BoxBlurOnCpu()

    return BlurOnGpu()
}
