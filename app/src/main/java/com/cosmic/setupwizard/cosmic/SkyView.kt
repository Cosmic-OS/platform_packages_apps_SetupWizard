/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.setupwizard.cosmic

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.cosmic.glass.Backdrop
import app.cosmic.sky.Scenery
import app.cosmic.world.Hero
import app.cosmic.world.PhoneTheme
import app.cosmic.world.drawAwayGas
import app.cosmic.world.drawAwayWorld
import java.time.LocalTime

/** The sky of the theme the phone wears, behind a page of the wizard. What it draws is kept for the glass in front of it. */
class SkyView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    val backdrop = Backdrop()

    /** Where the planet is. */
    var hero = CORNER

    private var theme = CosmicLook.theme(context)
    private val scope = CanvasDrawScope()
    private var openedAt = SystemClock.uptimeMillis()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private val place = IntArray(2)

    /** Whether the wallpaper draws the sky, and this only keeps it for the glass. */
    private var isBehind = false

    /** Leaves the sky to the wallpaper, which doesn't move when pages come and go. */
    fun leaveToWallpaper(window: Window) {
        if (hero !== CORNER || !SkyWallpaper.isUp) return
        isBehind = true
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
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
        val density = resources.displayMetrics.density
        val sky = { canvas: Canvas -> paint(context, scope, canvas, width, height, theme, hero) }
        if (isBehind) {
            getLocationOnScreen(place)
            backdrop.hold(place[0], place[1], width, height, density, sky)
        } else {
            backdrop.record(canvas, this, width, height, density, sky = sky)
        }
        // Somebody may leave the phone at a page for long, so the sky comes to rest.
        if (moves(theme) && SystemClock.uptimeMillis() - openedAt < MOVES_FOR) postInvalidateDelayed(FRAME)
    }

    /** A picture of the sky has arrived. */
    private val again = { invalidate() }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Scenery.listen(again)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        Scenery.ignore(again)
        backdrop.forget()
    }

    companion object {
        const val FRAME = 32L
        const val MOVES_FOR = 30_000L
        private const val FADE = 170L

        /** One clock for all pages and the wallpaper, so that the sky goes on from one to the next. */
        private var time = 12f
        private var toldAt = 0L

        private fun tellTime(): Float {
            val now = SystemClock.uptimeMillis()
            time += ((now - toldAt) / 1000f).coerceAtMost(0.1f)
            toldAt = now
            return time
        }

        fun moves(theme: PhoneTheme) = theme.motion.pace > 0 && ValueAnimator.areAnimatorsEnabled()

        fun paint(context: Context, scope: CanvasDrawScope, canvas: Canvas, width: Int, height: Int, theme: PhoneTheme, hero: Hero) {
            val time = tellTime()
            val hour = LocalTime.now().run { hour + minute / 60f }
            fun draw(what: DrawScope.() -> Unit) =
                scope.draw(Density(context), LayoutDirection.Ltr, ComposeCanvas(canvas), Size(width.toFloat(), height.toFloat()), what)
            draw { drawAwayGas(theme, time, hour) }
            draw { drawAwayWorld(theme, time, hour, hero = hero) }
        }

        val CORNER = Hero(0.92f, 0.70f, 0.44f)

        /** Behind the astronaut. */
        val WELCOME = Hero(0.5f, 0.36f, 0.36f)

        /** Out of the picture. */
        val NONE = Hero(0.5f, -1f, 0.3f)
    }
}
