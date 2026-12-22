// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.testing

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.unit.IntOffset
import com.timkrest.underlay.backdrop.BlurArea
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.backdrop.HostWindowEvents
import com.timkrest.underlay.backdrop.HostWindowEventsFactory
import com.timkrest.underlay.backdrop.SystemBlurBehind
import com.timkrest.underlay.backdrop.SystemBlurFactory
import com.timkrest.underlay.blur.SnapshotBlur
import com.timkrest.underlay.snapshot.HostCapture
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.LiveHost
import kotlinx.coroutines.CompletableDeferred

internal class FakeImage(private val name: String) : ImageBitmap {
    override val width: Int = 4
    override val height: Int = 4
    override val colorSpace: ColorSpace = ColorSpaces.Srgb
    override val hasAlpha: Boolean = true
    override val config: ImageBitmapConfig = ImageBitmapConfig.Argb8888

    override fun readPixels(
        buffer: IntArray,
        startX: Int,
        startY: Int,
        width: Int,
        height: Int,
        bufferOffset: Int,
        stride: Int,
    ) = Unit

    override fun prepareToDraw() = Unit

    override fun toString(): String = name
}

internal class BlurredImage(val capture: ImageBitmap, val sigma: Float) : HostImage {

    override fun draw(canvas: Canvas, area: Rect, clip: Path?, originInHost: IntOffset, colorFilter: ColorFilter?, alpha: Int) = Unit

    override fun toString(): String = "$capture blurred at $sigma"
}

internal class FakeHostCapture : HostCapture {

    val requests = mutableListOf<CompletableDeferred<ImageBitmap?>>()
    private var captures = 0

    override suspend fun capture(): ImageBitmap? = CompletableDeferred<ImageBitmap?>().also { requests += it }.await()

    fun landNext(): ImageBitmap = FakeImage("capture ${++captures}").also(::answer)

    fun fail() = answer(null)

    private fun answer(image: ImageBitmap?) {
        val request = requests.lastOrNull { !it.isCompleted } ?: error("no capture is waiting for an answer")
        request.complete(image)
    }
}

internal class FakeSnapshotBlur : SnapshotBlur {

    val sigmas = mutableListOf<Float>()
    var cacheClears = 0
        private set
    var isSuspending = false
    var runsOutOfMemory = false
    private val pending = mutableListOf<CompletableDeferred<Unit>>()

    override suspend fun blur(capture: ImageBitmap, sigma: Float): HostImage {
        sigmas += sigma
        if (runsOutOfMemory) throw OutOfMemoryError()
        if (isSuspending) CompletableDeferred<Unit>().also { pending += it }.await()
        return BlurredImage(capture, sigma)
    }

    fun finishPending() {
        val waiting = pending.toList()
        pending.clear()
        waiting.forEach { it.complete(Unit) }
    }

    override fun clearCache() {
        cacheClears++
    }
}

internal class FakeSystemBlur(var isEnabled: Boolean) : SystemBlurBehind {

    var appliedRadiusPx: Int? = null
        private set
    var appliedArea: BlurArea? = null
        private set
    var refusesUnderWindow = false
    var withdrawals = 0
        private set
    var isReleased = false
        private set
    private var onEnabledChange: () -> Unit = {}

    val factory: SystemBlurFactory = { onEnabledChange ->
        this.onEnabledChange = onEnabledChange
        this
    }

    override fun request(radiusPx: Int, area: BlurArea): Boolean {
        val isRefused = area == BlurArea.SnapshotOnly || (refusesUnderWindow && area is BlurArea.UnderWindow)
        val isGranted = isEnabled && !isRefused
        if (isGranted) {
            appliedRadiusPx = radiusPx
            appliedArea = area
        }
        return isGranted
    }

    override fun withdraw() {
        withdrawals++
        appliedRadiusPx = null
        appliedArea = null
    }

    override fun release() {
        isReleased = true
    }

    fun switch(isEnabled: Boolean) {
        this.isEnabled = isEnabled
        onEnabledChange()
    }
}

internal class FakeHostWindowEvents : HostWindowEvents {

    override var showsExternalContent = false
    var isFollowingDraws = false
        private set
    var isReleased = false
        private set
    private var onResize: () -> Unit = {}
    private var onDraw: () -> Unit = {}

    val factory: HostWindowEventsFactory = { onResize, onDraw ->
        this.onResize = onResize
        this.onDraw = onDraw
        this
    }

    override fun followDraws(isFollowing: Boolean) {
        isFollowingDraws = isFollowing
    }

    override fun release() {
        isReleased = true
    }

    fun resize() = onResize()

    fun draw() {
        if (isFollowingDraws) onDraw()
    }
}

internal class FakeLiveHost(override var isDrawable: Boolean) : LiveHost {

    var discards = 0
        private set
    var isStale = false

    override fun markStale() {
        isStale = true
    }

    override fun draw(
        canvas: Canvas,
        area: Rect,
        clip: Path?,
        originInHost: IntOffset,
        radius: BlurRadius,
        colorFilter: ColorFilter?,
        alpha: Int,
    ) = Unit

    override fun discard() {
        discards++
    }
}
