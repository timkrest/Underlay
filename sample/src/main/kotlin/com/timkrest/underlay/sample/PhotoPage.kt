// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview

private const val PHOTO_RATIO = 0.8f
private val PHOTO_BIASES = listOf(-0.35f, 0.75f, -1f, -0.35f, 0.75f, -1f)

@Composable
internal fun PhotoPage(contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(FEED_GUTTER),
    ) {
        items(PHOTO_BIASES) { bias ->
            Image(
                painter = painterResource(R.drawable.market),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(bias, 0f),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(PHOTO_RATIO)
                    .clip(FEED_CARD_SHAPE),
            )
        }
    }
}

@Preview(heightDp = 520)
@Composable
private fun PhotoPagePreview() {
    SampleTheme { PhotoPage(PaddingValues(FEED_GUTTER)) }
}
