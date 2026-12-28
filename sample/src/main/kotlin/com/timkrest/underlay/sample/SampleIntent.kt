// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.ui.unit.Dp

internal sealed interface SampleIntent {

    data class ShowPage(val page: SamplePage) : SampleIntent

    data class Open(val kind: OverlayKind) : SampleIntent

    data class ChangeBlurRadius(val blurRadius: Dp) : SampleIntent

    data class Flip(val toggle: LookToggle) : SampleIntent

    data class TakeSettings(val settings: UnderlaySettings) : SampleIntent

    data object Shuffle : SampleIntent

    data object Close : SampleIntent
}
