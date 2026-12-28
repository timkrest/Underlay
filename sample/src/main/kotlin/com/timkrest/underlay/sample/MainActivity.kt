// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {

    private val viewModel: SampleViewModel by viewModels()

    private val translucentOverlay = registerForActivityResult(TranslucentOverlayActivity.Contract) { settings ->
        if (settings != null) viewModel.accept(SampleIntent.TakeSettings(settings))
        viewModel.accept(SampleIntent.Close)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()

            LaunchedEffect(state.page) { window.showSystemBarIconsOver(state.page.isLight) }
            SampleScreen(state = state, onIntent = ::accept)
        }
    }

    private fun accept(intent: SampleIntent) {
        viewModel.accept(intent)
        if (intent == SampleIntent.Open(OverlayKind.TranslucentActivity)) translucentOverlay.launch(viewModel.state.value)
    }
}
