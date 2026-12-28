// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

private val GLYPH_WIDTH = 22.dp
private val GLYPH_HEIGHT = 32.dp
private val LINE = 1.5.dp
private val SCREEN_CORNER = 5.dp
private val PANEL_CORNER = 2.dp
private const val FROST_ALPHA = 0.3f

private val SCREEN = Rect(0f, 0f, 1f, 1f)
private val CARD = Rect(0.2f, 0.32f, 0.8f, 0.68f)
private val SHEET = Rect(0f, 0.56f, 1f, 1f)
private val VIEWS = listOf(Rect(0.2f, 0.28f, 0.8f, 0.46f), Rect(0.2f, 0.54f, 0.8f, 0.72f))
private val CARD_OVER_CUTOUT = Rect(0.2f, 0.18f, 0.8f, 0.5f)
private val CUTOUT = Rect(0.16f, 0.62f, 0.84f, 0.86f)
private val SCREEN_BEHIND = Rect(0f, 0f, 0.76f, 0.8f)
private val SCREEN_IN_FRONT = Rect(0.24f, 0.2f, 1f, 1f)

@Composable
internal fun OverlayGlyph(kind: OverlayKind, modifier: Modifier = Modifier) {
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    val overlay = MaterialTheme.colorScheme.primary

    Canvas(modifier.size(GLYPH_WIDTH, GLYPH_HEIGHT)) {
        when (kind) {
            HostedKind.DialogWindow -> {
                drawScreen(outline, frost = overlay)
                drawPanel(CARD, overlay)
            }

            HostedKind.PopupWindow -> {
                drawScreen(outline)
                drawPanel(CARD, overlay)
            }

            HostedKind.BottomSheet -> {
                drawScreen(outline, frost = overlay)
                clipPath(roundedPath(SCREEN)) { drawPanel(SHEET, overlay) }
            }

            HostedKind.ViewDialog -> {
                drawScreen(outline)
                for (view in VIEWS) drawPanel(view, overlay)
            }

            HostedKind.Spotlight -> {
                clipPath(roundedPath(CUTOUT), ClipOp.Difference) { drawScreen(outline, frost = overlay) }
                drawPanel(CARD_OVER_CUTOUT, overlay)
            }

            OverlayKind.TranslucentActivity -> {
                clipPath(roundedPath(SCREEN_IN_FRONT), ClipOp.Difference) { drawScreen(outline, bounds = SCREEN_BEHIND) }
                drawScreen(overlay, frost = overlay, bounds = SCREEN_IN_FRONT)
            }

            HostedKind.SameWindow -> {
                drawScreen(outline)
                drawPanel(CARD, overlay, Stroke(LINE.toPx()))
            }
        }
    }
}

private fun DrawScope.drawScreen(outline: Color, frost: Color = Color.Transparent, bounds: Rect = SCREEN) {
    val screen = bounds.scaledTo(size)
    val corner = CornerRadius(SCREEN_CORNER.toPx())
    drawRoundRect(frost.copy(alpha = frost.alpha * FROST_ALPHA), screen.topLeft, screen.size, corner)
    drawRoundRect(outline, screen.topLeft, screen.size, corner, Stroke(LINE.toPx()))
}

private fun DrawScope.drawPanel(bounds: Rect, color: Color, style: DrawStyle = Fill) {
    val panel = bounds.scaledTo(size)
    drawRoundRect(color, panel.topLeft, panel.size, CornerRadius(PANEL_CORNER.toPx()), style)
}

private fun DrawScope.roundedPath(bounds: Rect): Path =
    Path().apply { addRoundRect(RoundRect(bounds.scaledTo(size), CornerRadius(SCREEN_CORNER.toPx()))) }

private fun Rect.scaledTo(size: Size): Rect =
    Rect(left * size.width, top * size.height, right * size.width, bottom * size.height)

@Preview
@Composable
private fun OverlayGlyphPreview() {
    SampleTheme {
        Row(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            for (kind in OverlayKind.entries) OverlayGlyph(kind)
        }
    }
}
