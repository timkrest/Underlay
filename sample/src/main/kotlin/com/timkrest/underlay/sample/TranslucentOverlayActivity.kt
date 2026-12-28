// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.viewModels
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.timkrest.underlay.rememberUnderlayState

class TranslucentOverlayActivity : ComponentActivity() {

    private val viewModel: SampleViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isLight = viewModel.state.value.page.isLight
        enableEdgeToEdge()
        window.showSystemBarIconsOver(isLight)

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()

            SampleTheme(isLight = isLight) { TranslucentOverlay(state = state, onIntent = ::accept) }
        }
    }

    override fun finish() {
        setResult(RESULT_OK, Intent().putExtra(EXTRA_SETTINGS, viewModel.state.value.settings))
        super.finish()
    }

    private fun accept(intent: SampleIntent) {
        if (intent == SampleIntent.Close) finish() else viewModel.accept(intent)
    }

    internal object Contract : ActivityResultContract<SampleState, UnderlaySettings?>() {

        override fun createIntent(context: Context, input: SampleState): Intent =
            Intent(context, TranslucentOverlayActivity::class.java).putExtra(SampleViewModel.STATE, input)

        override fun parseResult(resultCode: Int, intent: Intent?): UnderlaySettings? =
            intent?.let { IntentCompat.getSerializableExtra(it, EXTRA_SETTINGS, UnderlaySettings::class.java) }
    }

    private companion object {
        const val EXTRA_SETTINGS = "settings"
    }
}

@Composable
private fun TranslucentOverlay(state: SampleState, onIntent: (SampleIntent) -> Unit, modifier: Modifier = Modifier) {
    val underlay = rememberUnderlayState()
    var luminance by remember { mutableStateOf<Float?>(null) }

    ModalArea(onDismiss = { onIntent(SampleIntent.Close) }, modifier = modifier) {
        OverlayCard(
            kind = OverlayKind.TranslucentActivity,
            state = state,
            source = underlay.source,
            luminance = luminance,
            onIntent = onIntent,
            modifier = Modifier
                .width(cardWidth())
                .clip(CARD_SHAPE)
                .sampleUnderlay(
                    settings = state.settings,
                    glass = LocalGlass.current,
                    state = underlay,
                    onLuminanceChange = { luminance = it },
                ),
        )
    }
}
