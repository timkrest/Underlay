// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.timkrest.underlay.UnderlayCutout
import com.timkrest.underlay.rememberUnderlayState

@Composable
internal fun OverlayHost(
    kind: HostedKind,
    state: SampleState,
    spotlight: UnderlayCutout,
    spotlightPadding: PaddingValues,
    onIntent: (SampleIntent) -> Unit,
) {
    key(kind) {
        val underlay = rememberUnderlayState()
        val onOverlayIntent: (SampleIntent) -> Unit = { intent ->
            onIntent(intent)
            if (intent == SampleIntent.Shuffle) underlay.refresh()
        }

        when (kind) {
            HostedKind.DialogWindow -> DialogOverlay(state, underlay, onOverlayIntent)
            HostedKind.PopupWindow -> PopupOverlay(state, underlay, onOverlayIntent)
            HostedKind.BottomSheet -> SheetOverlay(state, underlay, onOverlayIntent)
            HostedKind.ViewDialog -> ViewDialogOverlay(state, onIntent)
            HostedKind.Spotlight -> SpotlightOverlay(state, underlay, spotlight, spotlightPadding, onOverlayIntent)
            HostedKind.SameWindow -> InlineOverlay(state, underlay, onOverlayIntent)
        }
    }
}
