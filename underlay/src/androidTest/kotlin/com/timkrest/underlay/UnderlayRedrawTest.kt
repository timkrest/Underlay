// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class UnderlayRedrawTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var tint by mutableStateOf(TINT)
    private var onSourceChange by mutableStateOf<(UnderlaySource) -> Unit>({})
    private val underlay = UnderlayState()
    private val draws = AtomicInteger()
    private val countingDraws = Modifier.drawBehind { draws.incrementAndGet() }

    @Before
    fun showTheOverlay() {
        compose.setContent {
            Dialog(onDismissRequest = {}) {
                Box(
                    Modifier
                        .size(BACKDROP_SIZE)
                        .blurredUnderlay(16.dp, tint, fallback = Color.Yellow, state = underlay, onSourceChange = onSourceChange)
                        .then(countingDraws),
                )
            }
        }
        compose.awaitOrFail({ "no backdrop to redraw, the source is ${underlay.source}" }) { underlay.source?.isBackdrop() == true }
        settle()
    }

    @Test
    fun aNewListenerLeavesTheDrawingAlone() {
        val drawn = draws.get()

        onSourceChange = { source -> check(source != UnderlaySource.Fallback) }
        settle()

        assertEquals(drawn, draws.get(), "a listener that draws nothing redrew the overlay")
    }

    @Test
    fun aNewTintRedraws() {
        val drawn = draws.get()

        tint = Color.Red

        compose.awaitOrFail({ "the new tint was never drawn" }) { draws.get() > drawn }
    }

    private fun settle() {
        compose.waitForIdle()
        SystemClock.sleep(SETTLE_MILLIS)
    }

    private companion object {
        const val SETTLE_MILLIS = 500L
    }
}
