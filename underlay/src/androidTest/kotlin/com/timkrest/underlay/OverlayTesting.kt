// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.view.Choreographer
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource
import java.io.FileInputStream
import kotlin.test.assertNotNull

internal typealias Overlay = @Composable (content: @Composable () -> Unit) -> Unit

internal val inDialog: Overlay = { content -> Dialog(onDismissRequest = {}) { content() } }

internal val inUndimmedDialog: Overlay = { content ->
    Dialog(onDismissRequest = {}) {
        DropTheWindowDim()
        content()
    }
}

internal val inPopup: Overlay = { content -> Popup { content() } }

@Composable
internal fun DropTheWindowDim() {
    val window = dialogWindow()

    SideEffect { window?.setDimAmount(0f) }
}

@Composable
internal fun dialogWindow(): Window? = (LocalView.current.parent as? DialogWindowProvider)?.window

internal fun ComposeContentTestRule.showDialogWindow(): Window {
    var shown: Window? = null
    setContent {
        Dialog(onDismissRequest = {}) {
            shown = dialogWindow()
            Box(Modifier.size(64.dp))
        }
    }
    waitForIdle()
    return assertNotNull(shown, "a dialog owns a window")
}

private const val TIMEOUT_MILLIS = 20_000L

internal fun ComposeTestRule.awaitOrFail(failure: () -> String, condition: () -> Boolean) {
    try {
        waitUntil(TIMEOUT_MILLIS, condition)
    } catch (neverLanded: ComposeTimeoutException) {
        throw AssertionError("${failure()} within ${TIMEOUT_MILLIS}ms", neverLanded)
    }
}

internal fun ComposeTestRule.awaitLast(reported: List<UnderlaySource>, source: UnderlaySource) =
    awaitOrFail({ "never reached $source, reported $reported" }) { reported.lastOrNull() == source }

internal fun ComposeTestRule.awaitColor(expected: Color, place: String, state: () -> String = { "" }, point: () -> Offset?) {
    var shown: Color? = null
    awaitOrFail({ "expected $expected at $place, it shows $shown ${state()}" }) {
        shown = point()?.let { screenshot().colorAt(it) }
        shown?.matches(expected) == true
    }
}

internal typealias ActivityComposeRule = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

internal fun ActivityComposeRule.paintTheHostWindow(color: Color) = runOnUiThread {
    activity.window.setBackgroundDrawable(ColorDrawable(color.toArgb()))
}

internal fun ActivityComposeRule.onEveryFrame(action: () -> Unit, assertion: () -> Unit) {
    val choreographer = runOnUiThread { Choreographer.getInstance() }
    val repeated = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            action()
            choreographer.postFrameCallback(this)
        }
    }
    runOnUiThread { choreographer.postFrameCallback(repeated) }
    try {
        assertion()
    } finally {
        runOnUiThread { choreographer.removeFrameCallback(repeated) }
    }
}

internal fun ActivityComposeRule.whileInTheBackground(action: () -> Unit) {
    activityRule.scenario.moveToState(Lifecycle.State.CREATED)
    action()
    SystemClock.sleep(LONGER_THAN_EVERY_CAPTURE_ATTEMPT_MILLIS)
    activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
}

private const val LONGER_THAN_EVERY_CAPTURE_ATTEMPT_MILLIS = 1_000L

internal val TINT = Color.Green.copy(alpha = 0.5f)
internal val BACKDROP_SIZE = 120.dp
internal val BEHIND_THE_BACKDROP = Color.Magenta

internal fun UnderlaySource.isBackdrop(): Boolean = this == UnderlaySource.SystemBlur || this == UnderlaySource.Snapshot

internal fun isCrossWindowBlurEnabled(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false

    return InstrumentationRegistry.getInstrumentation()
        .targetContext
        .getSystemService<WindowManager>()
        ?.isCrossWindowBlurEnabled == true
}

class SystemBlurRule : ExternalResource() {

    private val batterySaver = DeviceSetting("global", "battery_saver_constants")
    private val reducedEffects = DeviceSetting("global", "disable_window_blurs")
    private var isSavingBattery = false
    private var hasReducedEffects = false

    override fun after() {
        reducedEffects.restore()
        if (isSavingBattery) stopSavingBattery()
        if (hasReducedEffects) untilCrossWindowBlurIs(isEnabled = true)
    }

    fun switchOff() {
        if (!isCrossWindowBlurEnabled()) return

        keepTheThemeWhileSavingBattery()
        isSavingBattery = true
        shell("cmd battery unplug")
        untilCrossWindowBlurIs(isEnabled = false) { shell("cmd power set-mode 1") }
    }

    fun reduceEffects() {
        hasReducedEffects = hasReducedEffects || isCrossWindowBlurEnabled()
        reducedEffects.set("1")
        untilCrossWindowBlurIs(isEnabled = false)
    }

    fun allowEffects() = reducedEffects.set("0")

    private fun keepTheThemeWhileSavingBattery() {
        batterySaver.set("enable_night_mode=false")
        untilTheSystem("battery saver never gave up the dark theme") { "enable_night_mode=true" !in shell("dumpsys power") }
    }

    private fun stopSavingBattery() {
        isSavingBattery = false
        untilCrossWindowBlurIs(isEnabled = true) { shell("cmd power set-mode 0") }
        shell("cmd battery reset")
        batterySaver.restore()
    }

    private fun untilCrossWindowBlurIs(isEnabled: Boolean, askTheSystem: () -> Unit = {}) =
        untilTheSystem("cross-window blur never became enabled=$isEnabled") {
            (isCrossWindowBlurEnabled() == isEnabled).also { isDone -> if (!isDone) askTheSystem() }
        }

    private fun untilTheSystem(failure: String, isDone: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (!isDone()) {
            check(SystemClock.uptimeMillis() < deadline) { failure }
            SystemClock.sleep(POLL_MILLIS)
        }
    }
}

class SoftKeyboardRule : ExternalResource() {

    private val shownWithHardKeyboard = DeviceSetting("secure", "show_ime_with_hard_keyboard")

    override fun before() = shownWithHardKeyboard.set("1")

    override fun after() = shownWithHardKeyboard.restore()
}

private class DeviceSetting(private val namespace: String, private val name: String) {

    private var original: String? = null

    fun set(value: String) {
        if (original == null) original = shell("settings get $namespace $name").trim().ifEmpty { UNSET }
        shell("settings put $namespace $name $value")
    }

    fun restore() {
        val original = original ?: return
        this.original = null
        shell(if (original == UNSET) "settings delete $namespace $name" else "settings put $namespace $name $original")
    }
}

private const val POLL_MILLIS = 50L
private const val UNSET = "null"

private fun shell(command: String): String {
    val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)

    return output.use { descriptor -> FileInputStream(descriptor.fileDescriptor).use { it.readBytes().decodeToString() } }
}
