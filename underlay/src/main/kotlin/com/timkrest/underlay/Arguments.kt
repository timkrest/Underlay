// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

private val FRACTIONS = 0f..1f

internal fun requireFraction(name: String, fraction: Float): Float {
    require(fraction in FRACTIONS) { "$name must be within $FRACTIONS, got $fraction" }
    return fraction
}

internal fun requireNotNegative(name: String, value: Float): Float {
    require(value.isFinite() && value >= 0f) { "$name must be finite and not negative, got $value" }
    return value
}
