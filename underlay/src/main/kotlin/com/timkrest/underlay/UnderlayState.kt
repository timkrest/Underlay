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

    private var reporter: UnderlayNode? = null

    public fun refresh() {
        refreshes++
    }

    internal fun report(reporter: UnderlayNode, source: UnderlaySource?) {
        this.reporter = reporter
        this.source = source
    }

    internal fun withdraw(reporter: UnderlayNode) {
        if (this.reporter !== reporter) return

        this.reporter = null
        source = null
    }
}

@Composable
public fun rememberUnderlayState(): UnderlayState = remember { UnderlayState() }
