/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.setupwizard.cosmic

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.cosmic.glass.Backdrop
import app.cosmic.world.Hero
import app.cosmic.world.drawAwayGas
import app.cosmic.world.drawAwayWorld
import java.time.LocalTime

/** The sky of the theme the phone wears, behind a page of the wizard. What it draws is kept for the glass in front of it. */
class SkyView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    val backdrop = Backdrop()

    /** Where the planet is. */
    var hero = CORNER

    private var theme = CosmicLook.theme(context)
    private val hour = LocalTime.now().run { hour + minute / 60f }
    private val gas = RenderNode("SetupGas").apply { setUseCompositingLayer(true, null) }
    private val scope = CanvasDrawScope()
    private var openedAt = SystemClock.uptimeMillis()
    private var drawnAt = 0L

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Fades over to the theme the phone wears now. */
    fun followTheme() {
        animate().alpha(0f).setDuration(FADE).withEndAction {
            theme = CosmicLook.theme(context)
            openedAt = SystemClock.uptimeMillis()
            invalidate()
            animate().alpha(1f).setDuration(FADE)
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        val now = SystemClock.uptimeMillis()
        if (drawnAt != 0L) time += ((now - drawnAt) / 1000f).coerceAtMost(0.1f)
        drawnAt = now
        backdrop.record(canvas, this, width, height, resources.displayMetrics.density) { sky ->
            if (sky.isHardwareAccelerated) drawGas(sky) else draw(sky) { drawAwayGas(theme, time, hour) }
            draw(sky) { drawAwayWorld(theme, time, hour, hero = hero) }
        }
        // Somebody may leave the phone at a page for long, so the sky comes to rest.
        if (ValueAnimator.areAnimatorsEnabled() && now - openedAt < MOVES_FOR) postInvalidateDelayed(FRAME) else drawnAt = 0
    }

    /** The cloud has no edges, so a third of the pixels will do. */
    private fun drawGas(sky: Canvas) {
        val detail = if (theme.world.dunes) 0.75f else 0.34f
        val w = (width * detail).toInt().coerceAtLeast(1)
        val h = (height * detail).toInt().coerceAtLeast(1)
        gas.setPosition(0, 0, w, h)
        val small = gas.beginRecording()
        small.scale(w / width.toFloat(), h / height.toFloat())
        draw(small) { drawAwayGas(theme, time, hour) }
        gas.endRecording()
        sky.save()
        sky.scale(width / w.toFloat(), height / h.toFloat())
        sky.drawRenderNode(gas)
        sky.restore()
    }

    private fun draw(canvas: Canvas, what: DrawScope.() -> Unit) =
        scope.draw(Density(context), LayoutDirection.Ltr, ComposeCanvas(canvas), Size(width.toFloat(), height.toFloat()), what)

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        backdrop.forget()
        gas.discardDisplayList()
    }

    companion object {
        private const val FRAME = 32L
        private const val MOVES_FOR = 30_000L
        private const val FADE = 170L

        /** One clock for all pages, so that the sky goes on from one to the next. */
        private var time = 12f

        private val CORNER = Hero(0.92f, 0.70f, 0.44f)

        /** Behind the astronaut. */
        val WELCOME = Hero(0.5f, 0.36f, 0.36f)

        /** Out of the picture. */
        val NONE = Hero(0.5f, -1f, 0.3f)
    }
}
