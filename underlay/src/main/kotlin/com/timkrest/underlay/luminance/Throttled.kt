// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.luminance

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class Throttled(
    private val scope: CoroutineScope,
    private val intervalMillis: Long,
    private val work: suspend () -> Unit,
) {

    private var runs: Job? = null
    private var isWanted = false

    fun request() {
        isWanted = true
        if (runs?.isActive == true) return

        runs = scope.launch {
            while (isWanted) {
                isWanted = false
                work()
                delay(intervalMillis)
            }
        }
    }

    fun cancel() {
        isWanted = false
        runs?.cancel()
    }
}
