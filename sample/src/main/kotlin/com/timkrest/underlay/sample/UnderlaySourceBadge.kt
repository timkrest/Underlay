// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.timkrest.underlay.UnderlaySource

@Composable
internal fun UnderlaySourceBadge(source: UnderlaySource?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(LocalGlass.current.control)
            .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(source.indicatorColor()),
        )
        Text(
            text = source.description(),
            color = LocalGlass.current.ink,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

private fun UnderlaySource?.description(): String = when (this) {
    UnderlaySource.SystemBlur -> "System blur"
    UnderlaySource.Snapshot -> "Snapshot"
    UnderlaySource.Fallback -> "Fallback"
    UnderlaySource.Pending, null -> "Capturing"
}

private fun UnderlaySource?.indicatorColor(): Color = when (this) {
    UnderlaySource.SystemBlur -> Color(0xFF30C463)
    UnderlaySource.Snapshot -> Color(0xFFF5A300)
    UnderlaySource.Fallback -> Color(0xFFFF5A4F)
    UnderlaySource.Pending, null -> Color(0xFF8E97A3)
}

@Preview
@Composable
private fun UnderlaySourceBadgePreview() {
    SampleTheme {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (source in UnderlaySource.entries) UnderlaySourceBadge(source)
        }
    }
}
