// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Stable
public class UnderlayState {

    internal var refreshes: Int by mutableIntStateOf(0)
        private set

    public var source: UnderlaySource? by mutableStateOf(null)
        private set

    private val sources = LinkedHashMap<UnderlayNode, UnderlaySource>()

    public fun refresh() {
        refreshes++
    }

    internal fun report(reporter: UnderlayNode, source: UnderlaySource) {
        sources[reporter] = source
        showLatestOverlay()
    }

    internal fun withdraw(reporter: UnderlayNode) {
        sources.remove(reporter)
        showLatestOverlay()
    }

    private fun showLatestOverlay() {
        source = sources.values.lastOrNull()
    }
}

@Composable
public fun rememberUnderlayState(): UnderlayState = remember { UnderlayState() }
