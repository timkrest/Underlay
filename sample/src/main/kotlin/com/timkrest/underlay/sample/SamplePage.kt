// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

internal enum class SamplePage(val label: String, val isLight: Boolean) {
    Feed("Feed", isLight = false),
    Article("Text", isLight = true),
    Photo("Photo", isLight = false),
}
