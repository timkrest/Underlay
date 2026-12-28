// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

internal val DOCK_SHAPE = RoundedCornerShape(28.dp)
private val TILE_SHAPE = RoundedCornerShape(16.dp)
private val SEGMENT_SHAPE = RoundedCornerShape(12.dp)
private val SEGMENTS_PADDING = 4.dp
private val DOCK_PADDING = 12.dp
private val DOCK_GAP = 8.dp
private val TILE_MIN_WIDTH = 76.dp
private val COLUMNS = 2..4
private const val BORDER_ALPHA = 0.1f
private const val CONTROL_ALPHA = 0.07f
private const val ENTRANCE_SHIFT = 0.25f

@Composable
internal fun ControlDock(
    page: SamplePage,
    onIntent: (SampleIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entrance = remember { Animatable(0f) }

    LaunchedEffect(Unit) { entrance.animateTo(1f) }

    Surface(
        modifier = modifier.graphicsLayer {
            alpha = entrance.value
            translationY = (1 - entrance.value) * size.height * ENTRANCE_SHIFT
        },
        shape = DOCK_SHAPE,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = BORDER_ALPHA)),
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(DOCK_PADDING),
            verticalArrangement = Arrangement.spacedBy(DOCK_GAP),
        ) {
            PageSwitch(page = page, onPageChange = { onIntent(SampleIntent.ShowPage(it)) })
            LauncherGrid(onOpen = { onIntent(SampleIntent.Open(it)) })
        }
    }
}

@Composable
private fun PageSwitch(page: SamplePage, onPageChange: (SamplePage) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(TILE_SHAPE)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = CONTROL_ALPHA))
            .padding(SEGMENTS_PADDING)
            .selectableGroup(),
    ) {
        for (candidate in SamplePage.entries) {
            val isSelected = candidate == page
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(SEGMENT_SHAPE)
                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onPageChange(candidate) })
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = candidate.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LauncherGrid(onOpen: (OverlayKind) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val columns = (maxWidth / (TILE_MIN_WIDTH * LocalDensity.current.fontScale)).toInt().coerceIn(COLUMNS)

        Column(verticalArrangement = Arrangement.spacedBy(DOCK_GAP)) {
            for (row in OverlayKind.entries.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(DOCK_GAP)) {
                    for (kind in row) LauncherTile(kind = kind, onClick = { onOpen(kind) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LauncherTile(kind: OverlayKind, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(TILE_SHAPE)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = CONTROL_ALPHA))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OverlayGlyph(kind)
        Text(
            text = kind.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Preview
@Composable
private fun ControlDockPreview() {
    SampleTheme {
        ControlDock(page = SamplePage.Feed, onIntent = { })
    }
}

@Preview(widthDp = 280)
@Composable
private fun LightControlRailPreview() {
    SampleTheme(isLight = true) {
        ControlDock(page = SamplePage.Article, onIntent = { })
    }
}
