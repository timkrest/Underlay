// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.runtime.Immutable
import java.io.Serializable

@Immutable
internal sealed interface OverlayKind : Serializable {
    val label: String
    val explanation: String
    val hasHostWindow: Boolean
    val takesEdge: Boolean
    val takesBorder: Boolean

    data object TranslucentActivity : OverlayKind {
        override val label = "Activity"
        override val explanation = "A translucent activity has no host window to take a snapshot of. " +
            "The system blur needs none; without it the card is the fallback color."
        override val hasHostWindow = false
        override val takesEdge = false
        override val takesBorder = false
    }

    companion object {
        val entries: List<OverlayKind> = listOf(
            HostedKind.DialogWindow,
            HostedKind.PopupWindow,
            HostedKind.BottomSheet,
            HostedKind.ViewDialog,
            HostedKind.Spotlight,
            TranslucentActivity,
            HostedKind.SameWindow,
        )
    }
}

internal enum class HostedKind(
    override val label: String,
    override val explanation: String,
    override val hasHostWindow: Boolean = true,
    override val takesEdge: Boolean = false,
    override val takesBorder: Boolean = takesEdge,
) : OverlayKind {

    DialogWindow(
        label = "Dialog",
        explanation = "A Compose Dialog as large as the screen. The underlay fills it, and the blur grows as the dialog opens.",
    ),

    PopupWindow(
        label = "Popup",
        explanation = "A window the size of this card. Touches outside go through: turn Live on and scroll the page.",
        takesEdge = true,
    ),

    BottomSheet(
        label = "Sheet",
        explanation = "A Material 3 ModalBottomSheet. Its window spans the screen, and so does the system blur. " +
            "Edge and Border follow the shape of the sheet, and a snapshot fills just that shape.",
        takesEdge = true,
    ),

    ViewDialog(
        label = "Views",
        explanation = "An android.app.Dialog with the underlay on a View: View.blurredUnderlay and a corner radius.",
        takesEdge = true,
    ),

    Spotlight(
        label = "Spotlight",
        explanation = "The panel below is cut out of the underlay and stays sharp.",
    ),

    SameWindow(
        label = "Inline",
        explanation = "An overlay in the activity's own window would blur itself, so it gets the fallback color.",
        hasHostWindow = false,
        takesBorder = true,
    ),
}
