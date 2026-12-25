// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertFalse

@RunWith(AndroidJUnit4::class)
class OverlayBeforeItsHostTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val systemBlur = SystemBlurRule()

    private lateinit var starting: ActivityScenario<ComponentActivity>
    private lateinit var host: View
    private lateinit var underlay: View
    private var wasHostAttachedFirst = false
    private var dismiss: () -> Unit = {}

    private val showsTheDialogOnStart = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            host = View(activity).apply { setBackgroundColor(Color.Red.toArgb()) }
            activity.setContentView(host)
            showADialogOver(activity)
            wasHostAttachedFirst = activity.window.decorView.isAttachedToWindow
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    @Before
    fun startAnActivityThatShowsItsDialogOnStart() {
        systemBlur.switchOff()
        val application = compose.activity.application
        application.registerActivityLifecycleCallbacks(showsTheDialogOnStart)
        starting = ActivityScenario.launch(ComponentActivity::class.java)
        application.unregisterActivityLifecycleCallbacks(showsTheDialogOnStart)
    }

    @After
    fun closeTheDialog() {
        compose.runOnUiThread { dismiss() }
        starting.close()
    }

    @Test
    fun aLiveSnapshotFollowsAHostAttachedAfterIt() {
        assertFalse(wasHostAttachedFirst, "the host window was attached before the dialog")
        awaitBackdropOf(Color.Red)

        compose.runOnUiThread { host.setBackgroundColor(Color.Blue.toArgb()) }
        awaitBackdropOf(Color.Blue)

        compose.runOnUiThread { host.setBackgroundColor(Color.Yellow.toArgb()) }
        awaitBackdropOf(Color.Yellow)
    }

    private fun showADialogOver(activity: Activity) {
        underlay = View(activity).apply {
            blurredUnderlay(BLUR_PX, TINT.toArgb(), Color.Green.toArgb(), liveSnapshot = true)
        }
        val content = FrameLayout(activity).apply {
            setBackgroundColor(BEHIND_THE_BACKDROP.toArgb())
            addView(underlay)
        }
        val dialog = Dialog(activity).apply {
            setContentView(content, ViewGroup.LayoutParams(DIALOG_PX, DIALOG_PX))
            window?.setDimAmount(0f)
            window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            show()
        }
        dismiss = dialog::dismiss
    }

    private fun awaitBackdropOf(host: Color) {
        val expected = host.tinted(TINT)
        compose.awaitOrFail({ "no $expected backdrop over the $host host, it is ${backdrop()}" }) { backdrop().matches(expected) }
    }

    private fun backdrop(): Color {
        val center = compose.runOnUiThread {
            val (left, top) = IntArray(2).also(underlay::getLocationOnScreen)
            Offset(left + underlay.width / 2f, top + underlay.height / 2f)
        }

        return screenshot().colorAt(center)
    }

    private companion object {
        const val BLUR_PX = 16f
        const val DIALOG_PX = 200
    }
}
