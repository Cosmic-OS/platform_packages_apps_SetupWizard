/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.setupwizard.cosmic

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.MotionEvent
import android.view.SurfaceHolder
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import app.cosmic.sky.Scenery
import app.cosmic.world.PhoneTheme
import com.cosmic.setupwizard.util.SetupWizardUtils

/**
 * The sky of the wizard as the phone's wallpaper, for as long as the phone is set up. Pages of other apps, which can't draw it,
 * let it through (see SetupSky in the framework), so there is one sky from the first page to the last.
 */
class SkyWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = Sky()

    private inner class Sky : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val scope = CanvasDrawScope()
        private var theme = read()
        private var movesUntil = 0L

        private val frame = Runnable { draw() }
        private val again = { soon(0) }
        private val leave = Runnable { remove(this@SkyWallpaper) }

        private val observer =
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    if (isSetUp(this@SkyWallpaper)) handler.postDelayed(leave, LEAVES_AFTER)
                    val next = read()
                    if (next == theme) return
                    theme = next
                    notifyColorsChanged()
                    soon(0)
                }
            }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(false)
            for (key in listOf(PhoneTheme.WORN, Settings.Secure.USER_SETUP_COMPLETE)) {
                contentResolver.registerContentObserver(Settings.Secure.getUriFor(key), false, observer)
            }
            Scenery.listen(again)
            // The phone was turned off at the very end.
            if (isSetUp(this@SkyWallpaper)) handler.postDelayed(leave, LEAVES_AFTER)
        }

        override fun onDestroy() {
            isUp = false
            handler.removeCallbacksAndMessages(null)
            contentResolver.unregisterContentObserver(observer)
            Scenery.ignore(again)
            super.onDestroy()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) stir() else handler.removeCallbacks(frame)
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = draw()

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            isUp = false
            handler.removeCallbacks(frame)
        }

        /** Somebody is here. */
        override fun onTouchEvent(event: MotionEvent) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) stir()
        }

        /** The system makes its colours of the theme's accent. */
        override fun onComputeColors(): WallpaperColors {
            val hints = if (theme.world.light) WallpaperColors.HINT_SUPPORTS_DARK_TEXT else WallpaperColors.HINT_SUPPORTS_DARK_THEME
            return WallpaperColors(Color.valueOf(theme.accent.toArgb()), null, null, hints)
        }

        private fun read(): PhoneTheme = CosmicLook.phoneTheme(this@SkyWallpaper)

        private fun stir() {
            movesUntil = SystemClock.uptimeMillis() + SkyView.MOVES_FOR
            soon(0)
        }

        private fun soon(delay: Long) {
            handler.removeCallbacks(frame)
            handler.postDelayed(frame, delay)
        }

        private fun draw() {
            val holder = surfaceHolder
            if (!holder.surface.isValid) return
            // Day and night come without a word.
            theme = read()
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: return
            try {
                canvas.drawColor(getColor(com.cosmic.setupwizard.R.color.sky_floor))
                SkyView.paint(this@SkyWallpaper, scope, canvas, canvas.width, canvas.height, theme, SkyView.CORNER)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
            isUp = true
            if (isVisible && SkyView.moves(theme) && SystemClock.uptimeMillis() < movesUntil) soon(SkyView.FRAME)
        }
    }

    companion object {
        private const val TAG = "SkyWallpaper"

        /** The home screen is there by then. */
        private const val LEAVES_AFTER = 4000L

        /** Whether there is something to see. The wizard's pages live in the same process. */
        @Volatile
        var isUp = false
            private set

        private fun isSetUp(context: Context) =
            Settings.Secure.getInt(context.contentResolver, Settings.Secure.USER_SETUP_COMPLETE, 0) != 0

        fun put(context: Context) {
            if (isSetUp(context) || SetupWizardUtils.hasLeanback(context) || SetupWizardUtils.isManagedProfile(context)) return
            val sky = ComponentName(context, SkyWallpaper::class.java)
            runCatching {
                    enable(context, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
                    val wallpaper = WallpaperManager.getInstance(context)
                    if (wallpaper.wallpaperInfo?.component != sky) wallpaper.setWallpaperComponent(sky)
                }
                .onFailure { Log.w(TAG, "No sky behind the pages of others", it) }
        }

        /** Gives the phone its own wallpaper back. */
        private fun remove(context: Context) {
            runCatching {
                    WallpaperManager.getInstance(context).clearWallpaper()
                    enable(context, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                }
                .onFailure { Log.w(TAG, "The sky of the wizard stays", it) }
        }

        /** It is off otherwise, so that no list of wallpapers has it. */
        private fun enable(context: Context, state: Int) =
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context, SkyWallpaper::class.java), state, PackageManager.DONT_KILL_APP)
    }
}
