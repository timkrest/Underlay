// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

internal interface LiveHost : HostImage {

    var sigma: Float

    val isDrawable: Boolean

    val isHidden: Boolean

    fun markStale()

    fun recordIfMissing()

    fun discard()
}
