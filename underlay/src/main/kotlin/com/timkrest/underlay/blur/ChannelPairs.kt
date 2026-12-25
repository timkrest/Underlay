// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

private const val WEIGHT_BITS = 16
internal const val WHOLE_WEIGHT = 1L shl WEIGHT_BITS

private const val ONE_IN_EACH_LANE = 0x00000001_00000001L
private const val LEVEL_IN_EACH_LANE = 0x000000FF_000000FFL
private const val FINE_LEVEL_IN_EACH_LANE = 0x0000FFFF_0000FFFFL

private const val FINENESS_BITS = 8
private const val HALF_A_LEVEL = ONE_IN_EACH_LANE shl (FINENESS_BITS - 1)

private const val HALF_A_WEIGHT = ONE_IN_EACH_LANE shl (WEIGHT_BITS - 1)

internal fun firstAndThirdChannels(pixel: Int): Long {
    val unsigned = pixel.toUInt().toLong()
    val thirdMovedToTheUpperLane = unsigned shl 16

    return ((unsigned or thirdMovedToTheUpperLane) and LEVEL_IN_EACH_LANE) shl FINENESS_BITS
}

internal fun secondAndFourthChannels(pixel: Int): Long = firstAndThirdChannels(pixel ushr 8)

internal fun pixelOf(firstAndThird: Long, secondAndFourth: Long): Int =
    roundedToLevels(firstAndThird) or (roundedToLevels(secondAndFourth) shl 8)

private fun roundedToLevels(pair: Long): Int {
    val levels = ((pair + HALF_A_LEVEL) ushr FINENESS_BITS) and LEVEL_IN_EACH_LANE
    val upperMovedToTheThirdChannel = levels ushr 16

    return (levels or upperMovedToTheThirdChannel).toInt()
}

internal fun weightedAverage(inner: Long, innerWeight: Long, edges: Long, edgeWeight: Long): Long =
    ((inner * innerWeight + edges * edgeWeight + HALF_A_WEIGHT) ushr WEIGHT_BITS) and FINE_LEVEL_IN_EACH_LANE
