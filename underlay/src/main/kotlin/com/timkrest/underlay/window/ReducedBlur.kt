// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.content.Context
import android.provider.Settings

private const val REDUCE_BLUR_EFFECTS = "disable_window_blurs"

internal fun Context.isBlurReduced(): Boolean = Settings.Global.getInt(contentResolver, REDUCE_BLUR_EFFECTS, 0) == 1
