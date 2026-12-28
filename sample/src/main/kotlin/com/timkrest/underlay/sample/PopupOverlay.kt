// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.timkrest.underlay.UnderlayState

@Composable
internal fun PopupOverlay(state: SampleState, underlay: UnderlayState, onIntent: (SampleIntent) -> Unit) {
    val onDismiss = { onIntent(SampleIntent.Close) }
    var luminance by remember { mutableStateOf<Float?>(null) }

    BackHandler(onBack = onDismiss)

    Popup(
        alignment = Alignment.Center,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false, dismissOnClickOutside = false),
    ) {
        OverlayCard(
            kind = HostedKind.PopupWindow,
            state = state,
            source = underlay.source,
            luminance = luminance,
            onIntent = onIntent,
            modifier = Modifier
                .width(cardWidth())
                .sampleUnderlay(
                    settings = state.settings,
                    glass = LocalGlass.current,
                    state = underlay,
                    shape = CARD_SHAPE,
                    onLuminanceChange = { luminance = it },
                ),
        )
    }
}
