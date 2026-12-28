// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.timkrest.underlay.UnderlayState
import com.timkrest.underlay.rememberUnderlayState

private val SCRIM = Color.Black.copy(alpha = 0.35f)

@Composable
internal fun InlineOverlay(
    state: SampleState,
    underlay: UnderlayState,
    onIntent: (SampleIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onDismiss = { onIntent(SampleIntent.Close) }
    var luminance by remember { mutableStateOf<Float?>(null) }

    BackHandler(onBack = onDismiss)

    ModalArea(onDismiss = onDismiss, modifier = modifier.background(SCRIM)) {
        OverlayCard(
            kind = HostedKind.SameWindow,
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

@Preview(heightDp = 480)
@Composable
private fun InlineOverlayPreview() {
    SampleTheme {
        InlineOverlay(
            state = SampleState(openKind = HostedKind.SameWindow),
            underlay = rememberUnderlayState(),
            onIntent = { },
        )
    }
}
