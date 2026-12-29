// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timkrest.underlay.UnderlaySource
import java.util.Locale
import kotlin.math.roundToInt

internal val CARD_CORNER = 28.dp
internal val CARD_SHAPE = RoundedCornerShape(CARD_CORNER)
internal val CARD_MARGIN = 20.dp
internal val CARD_PADDING = PaddingValues(20.dp)
private val CARD_MAX_WIDTH = 360.dp
private val CARD_SPACING = 12.dp

@Composable
internal fun cardWidth(): Dp {
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return minOf(CARD_MAX_WIDTH, windowWidth - CARD_MARGIN * 2)
}

@Composable
internal fun OverlayCard(
    kind: OverlayKind,
    state: SampleState,
    source: UnderlaySource?,
    luminance: Float?,
    onIntent: (SampleIntent) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CARD_SHAPE,
    contentPadding: PaddingValues = CARD_PADDING,
    header: @Composable ColumnScope.() -> Unit = { },
) {
    val isBorderedByUnderlay = LookToggle.Border in state.settings && LookToggle.Border.affects(kind, source)

    ReadableGlass(luminance) {
        Column(
            modifier = modifier
                .clip(shape)
                .border(1.dp, if (isBorderedByUnderlay) Color.Transparent else LocalGlass.current.border, shape)
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(CARD_SPACING),
        ) {
            header()
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(CARD_SPACING),
            ) {
                CardHeader(kind = kind, source = source, luminance = luminance)
                BlurControl(
                    blurRadius = state.settings.blurRadius,
                    enabled = source != UnderlaySource.Fallback,
                    onBlurRadiusChange = { onIntent(SampleIntent.ChangeBlurRadius(it)) },
                )
                LookToggles(kind = kind, source = source, settings = state.settings, onFlip = { onIntent(SampleIntent.Flip(it)) })
                if (source == UnderlaySource.SystemBlur) Caption("The system blur is always live and keeps the colors as they are.")
            }
            CardActions(
                canShuffle = state.canShuffle,
                onShuffle = { onIntent(SampleIntent.Shuffle) },
                onClose = { onIntent(SampleIntent.Close) },
            )
        }
    }
}

@Composable
private fun CardHeader(kind: OverlayKind, source: UnderlaySource?, luminance: Float?, modifier: Modifier = Modifier) {
    val glass = LocalGlass.current

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(CARD_SPACING)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = kind.label,
                color = glass.ink,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            UnderlaySourceBadge(source)
        }
        Text(text = kind.explanation, color = glass.secondaryInk, style = MaterialTheme.typography.bodyMedium)
        Caption("Luminance ${luminance?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "unknown"}")
    }
}

@Composable
private fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = LocalGlass.current.secondaryInk,
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
private fun BlurControl(blurRadius: Dp, enabled: Boolean, onBlurRadiusChange: (Dp) -> Unit, modifier: Modifier = Modifier) {
    val glass = LocalGlass.current

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Slider(
            value = blurRadius.value,
            onValueChange = { onBlurRadiusChange(it.dp) },
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = "Blur radius" },
            enabled = enabled,
            valueRange = 0f..MAX_BLUR_RADIUS.value,
            colors = SliderDefaults.colors(
                thumbColor = glass.ink,
                activeTrackColor = glass.ink,
                inactiveTrackColor = glass.control,
                disabledThumbColor = glass.disabledInk,
                disabledActiveTrackColor = glass.disabledInk,
                disabledInactiveTrackColor = glass.control,
            ),
        )
        Text(
            text = "Blur ${blurRadius.value.roundToInt()}",
            color = if (enabled) glass.ink else glass.disabledInk,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun LookToggles(
    kind: OverlayKind,
    source: UnderlaySource?,
    settings: UnderlaySettings,
    onFlip: (LookToggle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlass.current
    val colors = FilterChipDefaults.filterChipColors(
        containerColor = glass.control,
        labelColor = glass.ink,
        disabledContainerColor = glass.disabledControl,
        disabledLabelColor = glass.disabledInk,
        selectedContainerColor = glass.ink,
        selectedLabelColor = glass.onInk,
        disabledSelectedContainerColor = glass.control,
    )

    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (toggle in LookToggle.entries) {
            FilterChip(
                selected = toggle in settings,
                onClick = { onFlip(toggle) },
                label = { Text(text = toggle.name, maxLines = 1) },
                enabled = toggle.affects(kind, source),
                shape = CircleShape,
                border = null,
                colors = colors,
            )
        }
    }
}

@Composable
private fun CardActions(canShuffle: Boolean, onShuffle: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val glass = LocalGlass.current

    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (canShuffle) {
            Button(
                onClick = onShuffle,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = glass.control, contentColor = glass.ink),
            ) {
                Text(text = "Shuffle", maxLines = 1)
            }
        }
        Button(
            onClick = onClose,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(containerColor = glass.ink, contentColor = glass.onInk),
        ) {
            Text(text = "Close", maxLines = 1)
        }
    }
}

@Composable
private fun PreviewCard(state: SampleState, source: UnderlaySource, modifier: Modifier = Modifier) {
    OverlayCard(
        kind = HostedKind.PopupWindow,
        state = state,
        source = source,
        luminance = null,
        onIntent = { },
        modifier = modifier
            .width(CARD_MAX_WIDTH)
            .background(LocalGlass.current.fallback),
    )
}

@Preview
@Composable
private fun DarkOverlayCardPreview() {
    SampleTheme { PreviewCard(state = SampleState(openKind = HostedKind.PopupWindow), source = UnderlaySource.Snapshot) }
}

@Preview
@Composable
private fun LightOverlayCardPreview() {
    SampleTheme(isLight = true) { PreviewCard(state = SampleState(page = SamplePage.Article), source = UnderlaySource.SystemBlur) }
}
