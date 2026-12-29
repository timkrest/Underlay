// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import android.content.Context
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import com.timkrest.underlay.UnderlaySource
import com.timkrest.underlay.ViewUnderlay
import com.timkrest.underlay.blurredUnderlay

@Composable
internal fun ViewDialogOverlay(state: SampleState, onIntent: (SampleIntent) -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val glass = LocalGlass.current
    val composition = rememberCompositionContext()
    val currentState by rememberUpdatedState(state)
    val currentOnIntent by rememberUpdatedState(onIntent)
    var source by remember { mutableStateOf<UnderlaySource?>(null) }
    var luminance by remember { mutableStateOf<Float?>(null) }

    val dialog = remember(context) {
        ViewDialog(context, glass, onSourceChange = { source = it }, onLuminanceChange = { luminance = it }).apply {
            content.setParentCompositionContext(composition)
            content.setContent {
                OverlayCard(
                    kind = HostedKind.ViewDialog,
                    state = currentState,
                    source = source,
                    luminance = luminance,
                    onIntent = { intent ->
                        currentOnIntent(intent)
                        if (intent == SampleIntent.Shuffle) underlay.refresh()
                    },
                    modifier = Modifier.width(cardWidth()),
                )
            }
            setOnDismissListener { currentOnIntent(SampleIntent.Close) }
        }
    }

    SideEffect { dialog.underlay.show(state.settings, density) }

    DisposableEffect(dialog) {
        dialog.show()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}

private class ViewDialog(
    context: Context,
    glass: Glass,
    onSourceChange: ViewUnderlay.OnSourceChangeListener,
    onLuminanceChange: ViewUnderlay.OnLuminanceChangeListener,
) : ComponentDialog(context, R.style.Theme_Sample_ViewDialog) {

    val content = ComposeView(context)

    private val card = FrameLayout(context).apply {
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(content)
    }

    val underlay: ViewUnderlay = card.blurredUnderlay(
        blurRadius = 0f,
        tint = glass.tint.toArgb(),
        fallback = glass.fallback.toArgb(),
        onSourceChange = onSourceChange,
    ).also { it.onLuminanceChange = onLuminanceChange }

    init {
        val root = FrameLayout(context).apply {
            fitsSystemWindows = true
            setOnClickListener { cancel() }
            ViewCompat.replaceAccessibilityAction(this, AccessibilityActionCompat.ACTION_CLICK, "Close", null)
            addView(card, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        }
        setContentView(root, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        window?.apply {
            WindowCompat.setDecorFitsSystemWindows(this, false)
            showSystemBarIconsOver(glass.isLight)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) isNavigationBarContrastEnforced = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                attributes = attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
    }
}

private fun ViewUnderlay.show(settings: UnderlaySettings, density: Density) = with(density) {
    blurRadius = settings.blurRadius.toPx()
    cornerRadius = CARD_CORNER.toPx()
    liveSnapshot = LookToggle.Live in settings
    noise = settings.noise
    saturation = settings.saturation

    val edge = settings.edge
    if (edge == null) removeEdge() else setEdge(edge.width.toPx(), edge.refraction.toPx(), edge.blurRadius.toPx(), edge.dispersion)

    val border = settings.border
    if (border == null) removeBorder() else setBorder(border.width.toPx(), border.brightening)
}
