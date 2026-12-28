// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

private class Chapter(val title: String, val paragraphs: List<String>)

private val CHAPTERS = listOf(
    Chapter(
        title = "A window of its own",
        paragraphs = listOf(
            "A dialog lives in a window of its own, and a blur inside it stops at the edge of that window. " +
                "The activity below is a different surface, drawn by a different renderer.",
            "So the text you are reading never reaches the modifier that was meant to frost it. " +
                "Something has to carry it across.",
        ),
    ),
    Chapter(
        title = "What the system can do",
        paragraphs = listOf(
            "Since Android 12 the system can blur whatever is behind a window. It is always live and costs the app nothing.",
            "It also comes with conditions: the device has to support it, battery saver turns it off, " +
                "and it covers the window whole, corners included.",
        ),
    ),
    Chapter(
        title = "What a snapshot can do",
        paragraphs = listOf(
            "Everywhere else the activity is copied into a small picture, and the picture is blurred. " +
                "It can take a shape, more color, a grain and an edge that bends the light.",
            "A small picture is enough: a blur leaves no detail that a larger one would have kept.",
        ),
    ),
    Chapter(
        title = "When there is nothing to blur",
        paragraphs = listOf(
            "A translucent activity has no window of ours below it, and an overlay in the same window would blur itself.",
            "Both get a plain color. It is chosen to read well, so the text on top of it stays where it was.",
        ),
    ),
)

@Composable
internal fun ArticlePage(contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding + PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        items(CHAPTERS) { chapter ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = chapter.title,
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                for (paragraph in chapter.paragraphs) {
                    Text(
                        text = paragraph,
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

@Preview(heightDp = 520, showBackground = true)
@Composable
private fun ArticlePagePreview() {
    SampleTheme(isLight = true) { ArticlePage(PaddingValues(FEED_GUTTER)) }
}
