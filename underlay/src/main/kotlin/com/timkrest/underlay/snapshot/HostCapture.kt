// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import androidx.compose.ui.graphics.ImageBitmap

internal enum class HostAccess { Open, Hidden, Forbidden }

internal sealed interface CaptureResult {

    class Captured(val image: ImageBitmap) : CaptureResult

    data object Failed : CaptureResult

    data object HostClosed : CaptureResult
}

internal interface HostCapture {

    val access: HostAccess

    suspend fun capture(): CaptureResult
}
