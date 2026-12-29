// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timkrest.underlay.UnderlaySource
import java.io.Serializable

internal val MAX_BLUR_RADIUS: Dp = 48.dp
private val DEFAULT_BLUR_RADIUS: Dp = 24.dp

internal enum class LookToggle { Live, Grain, Vivid, Edge, Border }

@Immutable
internal data class UnderlaySettings(
    val blurRadius: Dp = DEFAULT_BLUR_RADIUS,
    private val switchedOn: Set<LookToggle> = emptySet(),
) : Serializable {

    operator fun contains(toggle: LookToggle): Boolean = toggle in switchedOn

    fun flip(toggle: LookToggle): UnderlaySettings =
        copy(switchedOn = if (toggle in switchedOn) switchedOn - toggle else switchedOn + toggle)
}

internal fun LookToggle.affects(kind: OverlayKind, source: UnderlaySource?): Boolean = when (this) {
    LookToggle.Grain -> true
    LookToggle.Live, LookToggle.Vivid -> source == UnderlaySource.Snapshot
    LookToggle.Edge -> kind.takesEdge && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    LookToggle.Border -> kind.takesBorder && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
}
