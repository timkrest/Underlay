// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

public enum class UnderlaySource {

    SystemBlur,

    Snapshot,

    Pending,

    Fallback,
}

internal val UnderlaySource.showsHost: Boolean get() = this == UnderlaySource.SystemBlur || this == UnderlaySource.Snapshot
