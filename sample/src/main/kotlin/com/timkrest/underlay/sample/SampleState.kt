// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.runtime.Immutable
import java.io.Serializable

@Immutable
internal data class SampleState(
    val page: SamplePage = SamplePage.Feed,
    val settings: UnderlaySettings = UnderlaySettings(),
    val openKind: OverlayKind? = null,
    val shuffles: Int = 0,
) : Serializable {

    val showsDock: Boolean
        get() = openKind == null || openKind == HostedKind.Spotlight

    val canShuffle: Boolean
        get() = page == SamplePage.Feed && openKind?.hasHostWindow == true
}

internal fun SampleState.reduce(intent: SampleIntent): SampleState = when (intent) {
    is SampleIntent.ShowPage -> copy(page = intent.page)
    is SampleIntent.Open -> copy(openKind = intent.kind)
    is SampleIntent.ChangeBlurRadius -> copy(settings = settings.copy(blurRadius = intent.blurRadius))
    is SampleIntent.Flip -> copy(settings = settings.flip(intent.toggle))
    is SampleIntent.TakeSettings -> copy(settings = intent.settings)
    SampleIntent.Shuffle -> copy(shuffles = shuffles + 1)
    SampleIntent.Close -> copy(openKind = null)
}
