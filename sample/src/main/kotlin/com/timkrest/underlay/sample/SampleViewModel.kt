// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow

internal class SampleViewModel(private val savedState: SavedStateHandle) : ViewModel() {

    val state: StateFlow<SampleState> = savedState.getStateFlow(STATE, SampleState())

    fun accept(intent: SampleIntent) {
        savedState[STATE] = state.value.reduce(intent)
    }

    companion object {
        const val STATE = "state"
    }
}
