// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timkrest.underlay.UnderlaySource

@Immutable
internal data class SampleState(
    val blurRadius: Dp = DEFAULT_BLUR_RADIUS,
    val openKind: OverlayKind? = null,
    val liveSnapshot: Boolean = false,
    val grain: Boolean = false,
    val page: SamplePage = SamplePage.Feed,
    val vivid: Boolean = false,
    val edge: Boolean = false,
    val backdropShift: Int = 0,
    val overlaySource: UnderlaySource? = null,
) {

    val hidesDock: Boolean
        get() = page != SamplePage.Feed && openKind is HostedKind && openKind != HostedKind.Spotlight

    companion object {

        val Saver = listSaver<SampleState, Any>(
            save = { state ->
                listOf(
                    state.blurRadius.value,
                    OverlayKind.entries.indexOf(state.openKind),
                    state.liveSnapshot,
                    state.backdropShift,
                    state.grain,
                    state.page.ordinal,
                    state.vivid,
                    state.edge,
                )
            },
            restore = { saved ->
                SampleState(
                    blurRadius = (saved[0] as Float).dp,
                    openKind = OverlayKind.entries.getOrNull(saved[1] as Int),
                    liveSnapshot = saved[2] as Boolean,
                    backdropShift = saved[3] as Int,
                    grain = saved[4] as Boolean,
                    page = SamplePage.entries[saved[5] as Int],
                    vivid = saved[6] as Boolean,
                    edge = saved[7] as Boolean,
                )
            },
        )
    }
}
