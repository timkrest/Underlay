// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

internal enum class SamplePage(val label: String, val glass: Glass) {
    Feed("Feed", DarkGlass),
    Article("Text", LightGlass),
    Photo("Photo", LightGlass),
}

private const val PARAGRAPH_COUNT = 24
private const val PHOTO_COUNT = 8
private const val PHOTO_RATIO = 0.8f
private val PHOTO_BIASES = listOf(-0.35f, 0.75f, -1f)

private const val PARAGRAPH = "A dialog lives in a window of its own, and a blur inside it stops at the edge of that window. " +
    "The activity below is a different surface, drawn by a different renderer, so the text you are reading never reaches " +
    "the modifier that was meant to frost it."

@Composable
internal fun ArticlePage(contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(PARAGRAPH_COUNT) { index ->
            if (index % 4 == 0) {
                Text(
                    text = "Chapter ${index / 4 + 1}",
                    color = Color.Black,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(text = PARAGRAPH, color = Color.Black, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
internal fun PhotoPage(contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = contentPadding) {
        items(PHOTO_COUNT) { index ->
            Image(
                painter = painterResource(R.drawable.market),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(PHOTO_BIASES[index % PHOTO_BIASES.size], 0f),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(PHOTO_RATIO),
            )
        }
    }
}

@Preview(heightDp = 520)
@Composable
private fun ArticlePagePreview() {
    SampleTheme { ArticlePage(PaddingValues(FEED_GUTTER)) }
}

@Preview(heightDp = 520)
@Composable
private fun PhotoPagePreview() {
    SampleTheme { PhotoPage(PaddingValues(0.dp)) }
}
