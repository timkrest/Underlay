// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.timkrest.underlay.UnderlayState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SheetOverlay(state: SampleState, underlay: UnderlayState, onIntent: (SampleIntent) -> Unit) {
    val glass = LocalGlass.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val shape = BottomSheetDefaults.ExpandedShape
    var luminance by remember { mutableStateOf<Float?>(null) }
    val hide: () -> Unit = {
        scope.launch {
            sheetState.hide()
            onIntent(SampleIntent.Close)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { onIntent(SampleIntent.Close) },
        sheetState = sheetState,
        shape = shape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        scrimColor = Color.Transparent,
        dragHandle = null,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Top) },
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = glass.isLight,
            isAppearanceLightNavigationBars = glass.isLight,
        ),
    ) {
        OverlayCard(
            kind = HostedKind.BottomSheet,
            state = state,
            source = underlay.source,
            luminance = luminance,
            onIntent = { intent -> if (intent == SampleIntent.Close) hide() else onIntent(intent) },
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .sampleUnderlay(
                    settings = state.settings,
                    glass = glass,
                    state = underlay,
                    shape = shape.takeIf { LookToggle.Edge in state.settings || LookToggle.Border in state.settings },
                    onLuminanceChange = { luminance = it },
                ),
            shape = shape,
            contentPadding = CARD_PADDING + WindowInsets.navigationBars.asPaddingValues(),
            header = { SheetHandle(Modifier.align(Alignment.CenterHorizontally)) },
        )
    }
}

@Composable
private fun SheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .size(width = 36.dp, height = 4.dp)
            .background(LocalGlass.current.disabledInk),
    )
}
