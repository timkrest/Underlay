// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.view.View
import androidx.compose.ui.unit.IntOffset

internal fun View.topLeftOnScreen(): IntOffset = IntArray(2).also(::getLocationOnScreen).let { (x, y) -> IntOffset(x, y) }

internal fun View.windowTopLeftOnScreen(): IntOffset = topLeftOnScreen() - topLeftInWindow()

internal fun View.topLeftInWindow(): IntOffset = IntArray(2).also(::getLocationInWindow).let { (x, y) -> IntOffset(x, y) }
