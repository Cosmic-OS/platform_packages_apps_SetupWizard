/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.setupwizard.cosmic

import android.app.UiModeManager
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.doOnLayout
import app.cosmic.glass.Backdrop
import app.cosmic.glass.GlassDrawable
import app.cosmic.glass.GlassKind
import app.cosmic.views.Letters
import app.cosmic.world.PhoneTheme
import app.cosmic.world.World
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.model.KeyPath
import com.cosmic.setupwizard.R
import com.google.android.setupdesign.GlifLayout
import com.google.android.setupdesign.GlifRecyclerLayout
import com.google.android.setupdesign.R as SudR

/** The theme the phone wears, and how the pages of the wizard wear it. */
object CosmicLook {
    /** The tag of views that are cards of glass. */
    private const val GLASS = "glass"

    /** The buttons that are a drop of glass. They come after the page is made. */
    private val DROPS = listOf(SudR.id.sud_floating_back_button, SudR.id.sud_floating_action_button, R.id.device_info, R.id.launch_accessibility)

    private const val LIGHT_LATER = "light_later"

    /** Whether the phone itself is dark. The wizard's pages may differ, see [followSky]. */
    fun isPhoneDark(context: Context): Boolean = isDark(context.applicationContext)

    fun isDark(context: Context): Boolean =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    fun theme(context: Context): PhoneTheme = PhoneTheme.read(context.contentResolver).at(isDark(context))

    /** The same for what isn't a page of the wizard. */
    fun phoneTheme(context: Context): PhoneTheme = PhoneTheme.read(context.contentResolver).at(isPhoneDark(context))

    /** Most skies are dark by day too, and need the light text of a dark phone. */
    fun followSky(context: Context) {
        val isLight = PhoneTheme.read(context.contentResolver).at(isPhoneDark(context)).world.light
        AppCompatDelegate.setDefaultNightMode(if (isLight) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES)
    }

    /**
     * Makes the phone dark or light. Pages of other apps stand on the same sky, and take the colour of their text from that, so a
     * light phone with a dark sky has to wait until the end, see [settleMode].
     */
    fun chooseMode(context: Context, dark: Boolean) {
        val waits = !dark && !PhoneTheme.read(context.contentResolver).world.light
        choices(context).edit().putBoolean(LIGHT_LATER, waits).apply()
        if (!waits) context.getSystemService(UiModeManager::class.java).setNightModeActivated(dark)
    }

    fun isDarkChosen(context: Context) = isPhoneDark(context) && !choices(context).getBoolean(LIGHT_LATER, false)

    fun settleMode(context: Context) {
        if (!choices(context).getBoolean(LIGHT_LATER, false)) return
        context.getSystemService(UiModeManager::class.java).setNightModeActivated(false)
        choices(context).edit().remove(LIGHT_LATER).apply()
    }

    private fun choices(context: Context) = context.applicationContext.getSharedPreferences("look", Context.MODE_PRIVATE)

    /** Lets the whole phone wear [world]. The launcher, which keeps the themes, is asked to go there on its first start. */
    fun wear(context: Context, world: World) {
        Settings.Secure.putString(context.contentResolver, PhoneTheme.WORN, PhoneTheme(world).toString())
        Settings.Secure.putString(context.contentResolver, PhoneTheme.ASKED, world.id)
    }

    fun typeface(context: Context): Typeface? = ResourcesCompat.getFont(context, app.cosmic.R.font.cosmic_jost)

    fun glass(view: View, backdrop: Backdrop, kind: GlassKind = GlassKind.CARD): GlassDrawable {
        val theme = theme(view.context)
        val sheet = theme.world.sheet
        val tint =
            if (!isDark(view.context)) Color(0xFFF7F7FB)
            else Color((0.05f + sheet.red * 0.72f) / 2, (0.06f + sheet.green * 0.72f) / 2, (0.095f + sheet.blue * 0.72f) / 2)
        val metrics = view.resources.displayMetrics
        // A drop is as round as it is high.
        val corner = if (kind == GlassKind.CHIP) metrics.heightPixels.toFloat() else view.resources.getDimension(R.dimen.setup_design_items_group_corner_radius)
        return GlassDrawable(view, { backdrop }, tint, Dp(corner / metrics.density), kind, thickness = theme.glass)
    }

    /** Gives a moving picture that was drawn in Android's blue and grey the colours of the theme. */
    fun dye(picture: LottieAnimationView) {
        val theme = theme(picture.context)
        val isDark = isDark(picture.context)
        val ink = theme.ink.toArgb()
        val accent = theme.accent.toArgb()
        val card = if (isDark) ColorUtils.blendARGB(AndroidColor.BLACK, accent, 0.12f) else AndroidColor.WHITE

        fun dyed(colour: Int): Int {
            val parts = listOf(AndroidColor.red(colour), AndroidColor.green(colour), AndroidColor.blue(colour))
            val strength = parts.max() - parts.min()
            val new = when {
                strength > 0x60 -> accent
                strength > 0x14 -> ColorUtils.blendARGB(card, accent, 0.5f)
                parts.min() > 0xF8 -> card
                parts.min() > 0xA0 -> ColorUtils.blendARGB(card, ink, 0.24f)
                else -> ColorUtils.blendARGB(card, ink, 0.8f)
            }
            return ColorUtils.setAlphaComponent(new, AndroidColor.alpha(colour))
        }
        val everything = KeyPath("**")
        for (paint in listOf(LottieProperty.COLOR, LottieProperty.STROKE_COLOR)) {
            picture.addValueCallback(everything, paint) { frame ->
                ColorUtils.blendARGB(dyed(frame.startValue), dyed(frame.endValue), frame.interpolatedKeyframeProgress.coerceIn(0f, 1f))
            }
        }
    }

    /** Lets the sky through the page, and makes its cards and groups of settings glass. */
    fun dress(page: GlifLayout, sky: SkyView) {
        page.setBackgroundBaseColor(ColorStateList.valueOf(AndroidColor.TRANSPARENT))
        // As the steps among them that are pages of Settings.
        page.headerTextView?.typeface = Letters.body(page.context)
        dressCards(page, sky.backdrop)
        page.doOnLayout {
            for (button in DROPS.mapNotNull { page.findViewById<View>(it) }) {
                button.backgroundTintList = null
                button.background = glass(button, sky.backdrop, GlassKind.CHIP)
            }
        }
        if (page is GlifRecyclerLayout) page.recyclerView.addItemDecoration(GlassGroups(page.recyclerView, sky.backdrop))
    }

    fun dressCards(view: View, backdrop: Backdrop) {
        if (view.tag == GLASS) view.background = glass(view, backdrop)
        if (view is ViewGroup) view.children.forEach { dressCards(it, backdrop) }
    }
}
