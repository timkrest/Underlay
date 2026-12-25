// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class ReducedBlurTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private val reported = CopyOnWriteArrayList<UnderlaySource>()

    @Test
    fun aDialogOpensWithTheFallback() = assertOpensWithTheFallback(liveSnapshot = false)

    @Test
    fun aLiveDialogOpensWithTheFallback() = assertOpensWithTheFallback(liveSnapshot = true)

    @Test
    fun anOpenDialogFollowsTheSetting() = assertFollowsTheSetting(liveSnapshot = false)

    @Test
    fun anOpenDialogWithoutSystemBlurFollowsTheSetting() {
        systemBlur.switchOff()

        assertFollowsTheSetting(liveSnapshot = false)
    }

    @Test
    fun aLiveDialogFollowsTheSetting() {
        systemBlur.switchOff()

        assertFollowsTheSetting(liveSnapshot = true)
    }

    private fun assertOpensWithTheFallback(liveSnapshot: Boolean) {
        systemBlur.reduceEffects()

        showDialog(liveSnapshot)
        awaitSource("the fallback") { it == UnderlaySource.Fallback }

        assertEquals(listOf(UnderlaySource.Fallback), reported.toList())
    }

    private fun assertFollowsTheSetting(liveSnapshot: Boolean) {
        systemBlur.allowEffects()
        showDialog(liveSnapshot)
        awaitSource("a backdrop") { it.isBackdrop() }

        compose.whileInTheBackground { systemBlur.reduceEffects() }
        awaitSource("the fallback") { it == UnderlaySource.Fallback }

        compose.whileInTheBackground { systemBlur.allowEffects() }
        awaitSource("a backdrop again") { it.isBackdrop() }
    }

    private fun showDialog(liveSnapshot: Boolean) = compose.setContent {
        inDialog {
            Box(
                Modifier
                    .size(BACKDROP_SIZE)
                    .blurredUnderlay(
                        blurRadius = 16.dp,
                        tint = TINT,
                        fallback = Color.DarkGray,
                        liveSnapshot = liveSnapshot,
                        onSourceChange = { reported += it },
                    ),
            )
        }
    }

    private fun awaitSource(expected: String, condition: (UnderlaySource) -> Boolean) {
        compose.awaitOrFail({ "never reached $expected, reported $reported" }) { reported.lastOrNull()?.let(condition) == true }
    }
}
