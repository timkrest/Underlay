// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color.TRANSPARENT
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.timkrest.underlay.test.R as TestR

@RunWith(AndroidJUnit4::class)
class ForceDarkTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private lateinit var dialog: Dialog
    private lateinit var overlay: FrameLayout
    private lateinit var whitePatch: View

    @Before
    fun leaveTheSystemBlurOut() {
        assumeTrue("force dark arrives in API 29", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        systemBlur.switchOff()
    }

    @After
    fun closeTheOverlay() {
        if (::dialog.isInitialized) compose.runOnUiThread { dialog.dismiss() }
    }

    @Test
    fun aDarkCaptureStaysDark() = assertTheHostKeepsItsColor(DARK, liveSnapshot = false)

    @Test
    fun aLightCaptureStaysLight() = assertTheHostKeepsItsColor(LIGHT, liveSnapshot = false)

    @Test
    fun aDarkLiveHostStaysDark() = assertTheHostKeepsItsColor(DARK, liveSnapshot = true)

    private fun assertTheHostKeepsItsColor(host: Color, liveSnapshot: Boolean) {
        compose.setContent { Box(Modifier.fillMaxSize().background(host)) }
        showForceDarkDialog(liveSnapshot)

        compose.awaitOrFail({ "force dark is off, white shows as ${whitePatch.colorOnScreen()}" }) {
            whitePatch.colorOnScreen().luminance() < DARKENED_LUMINANCE
        }
        compose.awaitOrFail({ "the $host host shows as ${overlay.colorOnScreen()}" }) {
            overlay.colorOnScreen().matches(host)
        }
    }

    private fun showForceDarkDialog(liveSnapshot: Boolean) = compose.runOnUiThread {
        dialog = Dialog(compose.activity.atNight())
        val window = checkNotNull(dialog.window)
        (window.decorView.context as ContextThemeWrapper).setTheme(TestR.style.Theme_ForceDark)
        overlay = FrameLayout(dialog.context)
        whitePatch = View(dialog.context).apply { setBackgroundColor(Color.White.toArgb()) }
        overlay.addView(whitePatch, FrameLayout.LayoutParams(PATCH_PX, PATCH_PX))
        dialog.setContentView(overlay)
        window.setLayout(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        overlay.blurredUnderlay(blurRadius = 16f, tint = TRANSPARENT, fallback = Color.Red.toArgb(), liveSnapshot)
        dialog.show()
    }

    private fun Context.atNight(): Context = ContextThemeWrapper(this, TestR.style.Theme_ForceDark).apply {
        applyOverrideConfiguration(Configuration().apply { uiMode = Configuration.UI_MODE_NIGHT_YES })
    }

    private fun View.colorOnScreen(): Color {
        val location = IntArray(2).also(::getLocationOnScreen)

        return screenshot().colorAt(Offset(location[0] + width / 2f, location[1] + height / 2f))
    }

    private companion object {
        const val PATCH_PX = 200
        const val DARKENED_LUMINANCE = 0.3f
        val DARK = Color(0xFF262626)
        val LIGHT = Color(0xFFF2F2F2)
    }
}
