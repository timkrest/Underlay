// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.timkrest.underlay.rememberUnderlayCutout
import com.timkrest.underlay.underlayCutout

private const val HERO_RATIO = 1.8f
private const val WIDE_HERO_RATIO = 3f
private const val STATUS_BAR_PROTECTION_ALPHA = 0.85f
private val DOCK_MARGIN = 12.dp
private val RAIL_WIDTH = 280.dp

@Composable
internal fun SampleScreen(state: SampleState, onIntent: (SampleIntent) -> Unit, modifier: Modifier = Modifier) {
    val tiles = rememberGradientTiles()

    SampleTheme(isLight = state.page.isLight) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            if (tiles != null) PageWithOverlays(state = state, tiles = tiles, onIntent = onIntent)
        }
    }
}

@Composable
private fun PageWithOverlays(
    state: SampleState,
    tiles: GradientTiles,
    onIntent: (SampleIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dockHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize
    val isWide = windowSize.width > windowSize.height
    val dockReserve = if (isWide) PaddingValues(end = RAIL_WIDTH + DOCK_MARGIN) else PaddingValues(bottom = dockHeight + DOCK_MARGIN)
    val spotlight = rememberUnderlayCutout(DOCK_SHAPE)

    Box(modifier = modifier.fillMaxSize()) {
        Page(
            state = state,
            tiles = tiles,
            heroRatio = if (isWide) WIDE_HERO_RATIO else HERO_RATIO,
            contentPadding = WindowInsets.safeDrawing.asPaddingValues() + dockReserve + PaddingValues(FEED_GUTTER),
        )
        StatusBarProtection(Modifier.align(Alignment.TopCenter))
        if (state.showsDock) {
            ControlDock(
                page = state.page,
                onIntent = onIntent,
                modifier = Modifier
                    .align(if (isWide) Alignment.CenterEnd else Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(DOCK_MARGIN)
                    .then(if (isWide) Modifier.width(RAIL_WIDTH) else Modifier)
                    .onSizeChanged { dockHeight = with(density) { it.height.toDp() } }
                    .underlayCutout(spotlight),
            )
        }

        val openKind = state.openKind
        if (openKind is HostedKind) {
            OverlayHost(
                kind = openKind,
                state = state,
                spotlight = spotlight,
                spotlightPadding = dockReserve + PaddingValues(DOCK_MARGIN),
                onIntent = onIntent,
            )
        }
    }
}

@Composable
private fun Page(
    state: SampleState,
    tiles: GradientTiles,
    heroRatio: Float,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    when (state.page) {
        SamplePage.Feed -> FeedPage(
            tiles = tiles,
            deviceInfo = deviceInfo(rememberCrossWindowBlurEnabled()),
            contentPadding = contentPadding,
            heroRatio = heroRatio,
            modifier = modifier,
            shift = state.shuffles,
        )

        SamplePage.Article -> ArticlePage(contentPadding, modifier)
        SamplePage.Photo -> PhotoPage(contentPadding, modifier)
    }
}

@Composable
private fun StatusBarProtection(modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars)
            .background(MaterialTheme.colorScheme.background.copy(alpha = STATUS_BAR_PROTECTION_ALPHA)),
    )
}

@Composable
internal operator fun PaddingValues.plus(other: PaddingValues): PaddingValues {
    val layoutDirection = LocalLayoutDirection.current
    return PaddingValues(
        start = calculateStartPadding(layoutDirection) + other.calculateStartPadding(layoutDirection),
        top = calculateTopPadding() + other.calculateTopPadding(),
        end = calculateEndPadding(layoutDirection) + other.calculateEndPadding(layoutDirection),
        bottom = calculateBottomPadding() + other.calculateBottomPadding(),
    )
}

private fun deviceInfo(crossWindowBlur: Boolean?): String {
    val blur = when (crossWindowBlur) {
        null -> "no cross-window blur below 31"
        true -> "cross-window blur on"
        false -> "cross-window blur off"
    }
    return "API ${Build.VERSION.SDK_INT} · $blur"
}

@Preview
@Composable
private fun SampleScreenPreview() {
    SampleScreen(state = SampleState(), onIntent = { })
}
