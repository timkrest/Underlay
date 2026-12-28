// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.content.res.Configuration
import android.os.SystemClock
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ConfigurationChangeTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private var hostColor by mutableStateOf(Color.Red)
    private var overlayView: View? = null
    private val underlay = UnderlayState()

    @Volatile
    private var centerOnScreen: Offset? = null

    @Test
    fun aConfigurationChangeRetakesTheSnapshot() {
        systemBlur.switchOff()
        compose.setContent {
            Box(Modifier.fillMaxSize().background(hostColor))
            inUndimmedDialog {
                overlayView = LocalView.current
                Box(
                    Modifier
                        .size(BACKDROP_SIZE)
                        .reportCenterOnScreen { centerOnScreen = it }
                        .blurredUnderlay(blurRadius = 16.dp, tint = TINT, fallback = BEHIND_THE_BACKDROP, state = underlay),
                )
            }
        }
        compose.awaitOrFail({ "no snapshot, the source is ${underlay.source}" }) { underlay.source == UnderlaySource.Snapshot }
        SystemClock.sleep(FADE_IN_MILLIS)
        awaitBackdropOf(Color.Red)
        hostColor = Color.Blue
        awaitHostOf(Color.Blue)
        assertTrue(isBackdropOf(Color.Red), "the snapshot followed the host by itself")

        compose.runOnUiThread { checkNotNull(overlayView).run { dispatchConfigurationChanged(resources.configuration.inOtherUiMode()) } }

        awaitBackdropOf(Color.Blue)
    }

    private fun Configuration.inOtherUiMode() = Configuration(this).apply { uiMode = uiMode xor Configuration.UI_MODE_NIGHT_MASK }

    private fun awaitBackdropOf(host: Color) = compose.awaitOrFail({ "no backdrop of a $host host" }) { isBackdropOf(host) }

    private fun awaitHostOf(color: Color) = compose.awaitOrFail({ "the host never turned $color" }) {
        val center = centerOnScreen ?: return@awaitOrFail false
        screenshot().colorAt(Offset(center.x, center.y / 2f)).matches(color)
    }

    private fun isBackdropOf(host: Color): Boolean {
        val center = centerOnScreen ?: return false

        return screenshot().colorAt(center).matches(host.tinted(TINT))
    }

    private companion object {
        const val FADE_IN_MILLIS = 300L
    }
}
