// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.view.View
import androidx.core.view.ancestors

internal fun View.isDrawnOnTheGpu(): Boolean =
    isHardwareAccelerated && !hasSoftwareLayer && ancestors.none { it is View && it.hasSoftwareLayer }

private val View.hasSoftwareLayer: Boolean get() = layerType == View.LAYER_TYPE_SOFTWARE
