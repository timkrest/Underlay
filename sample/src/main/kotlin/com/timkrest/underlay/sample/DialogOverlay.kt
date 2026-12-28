// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.timkrest.underlay.UnderlayCutout
import com.timkrest.underlay.UnderlayState

private const val ENTRANCE_MILLIS = 400

@Composable
internal fun DialogOverlay(state: SampleState, underlay: UnderlayState, onIntent: (SampleIntent) -> Unit) {
    val glass = LocalGlass.current
    val entrance = remember { Animatable(0f) }
    var luminance by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(Unit) { entrance.animateTo(1f, tween(ENTRANCE_MILLIS)) }

    FullWindowDialog(
        onDismiss = { onIntent(SampleIntent.Close) },
        modifier = Modifier.sampleUnderlay(
            settings = state.settings,
            glass = glass,
            state = underlay,
            tint = glass.windowTint,
            progress = entrance::value,
            onLuminanceChange = { luminance = it },
        ),
    ) {
        OverlayCard(
            kind = HostedKind.DialogWindow,
            state = state,
            source = underlay.source,
            luminance = luminance,
            onIntent = onIntent,
            modifier = Modifier
                .width(cardWidth())
                .background(glass.cardInWindow, CARD_SHAPE),
        )
    }
}

@Composable
internal fun SpotlightOverlay(
    state: SampleState,
    underlay: UnderlayState,
    cutout: UnderlayCutout,
    contentPadding: PaddingValues,
    onIntent: (SampleIntent) -> Unit,
) {
    val glass = LocalGlass.current
    var luminance by remember { mutableStateOf<Float?>(null) }

    FullWindowDialog(
        onDismiss = { onIntent(SampleIntent.Close) },
        modifier = Modifier.sampleUnderlay(
            settings = state.settings,
            glass = glass,
            state = underlay,
            tint = glass.windowTint,
            cutout = cutout,
            onLuminanceChange = { luminance = it },
        ),
        contentPadding = contentPadding,
        contentAlignment = Alignment.BottomCenter,
    ) {
        OverlayCard(
            kind = HostedKind.Spotlight,
            state = state,
            source = underlay.source,
            luminance = luminance,
            onIntent = onIntent,
            modifier = Modifier
                .fillMaxWidth()
                .background(glass.cardInWindow, CARD_SHAPE),
        )
    }
}

@Composable
private fun FullWindowDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(CARD_MARGIN),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val isLight = LocalGlass.current.isLight

        SideEffect {
            window?.setDimAmount(0f)
            window?.showSystemBarIconsOver(isLight)
        }

        ModalArea(
            onDismiss = onDismiss,
            modifier = modifier,
            contentPadding = contentPadding,
            contentAlignment = contentAlignment,
            content = content,
        )
    }
}
