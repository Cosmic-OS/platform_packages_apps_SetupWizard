/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.setupwizard.cosmic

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
import app.cosmic.glass.Backdrop
import app.cosmic.glass.GlassDrawable
import app.cosmic.views.Letters
import app.cosmic.world.PhoneTheme
import app.cosmic.world.World
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.model.KeyPath
import com.cosmic.setupwizard.R
import com.google.android.setupdesign.GlifLayout
import com.google.android.setupdesign.GlifRecyclerLayout

/** The theme the phone wears, and how the pages of the wizard wear it. */
object CosmicLook {
    /** The tag of views that are cards of glass. */
    private const val GLASS = "glass"

    /** Whether the phone itself is dark. The wizard's pages may differ, see [followSky]. */
    fun isPhoneDark(context: Context): Boolean = isDark(context.applicationContext)

    fun isDark(context: Context): Boolean =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    fun theme(context: Context): PhoneTheme = PhoneTheme.read(context.contentResolver).at(isDark(context))

    /** Most skies are dark by day too, and need the light text of a dark phone. */
    fun followSky(context: Context) {
        val isLight = PhoneTheme.read(context.contentResolver).at(isPhoneDark(context)).world.light
        AppCompatDelegate.setDefaultNightMode(if (isLight) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES)
    }

    /** Lets the whole phone wear [world]. The launcher, which keeps the themes, is asked to go there on its first start. */
    fun wear(context: Context, world: World) {
        Settings.Secure.putString(context.contentResolver, PhoneTheme.WORN, PhoneTheme(world).toString())
        Settings.Secure.putString(context.contentResolver, PhoneTheme.ASKED, world.id)
    }

    fun typeface(context: Context): Typeface? = ResourcesCompat.getFont(context, app.cosmic.R.font.cosmic_jost)

    fun glass(view: View, backdrop: Backdrop): GlassDrawable {
        val theme = theme(view.context)
        val sheet = theme.world.sheet
        val tint =
            if (!isDark(view.context)) Color(0xFFF7F7FB)
            else Color((0.05f + sheet.red * 0.72f) / 2, (0.06f + sheet.green * 0.72f) / 2, (0.095f + sheet.blue * 0.72f) / 2)
        val metrics = view.resources.displayMetrics
        val corner = view.resources.getDimension(R.dimen.setup_design_items_group_corner_radius) / metrics.density
        return GlassDrawable(view, { backdrop }, tint, Dp(corner), thickness = theme.glass)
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
        if (page is GlifRecyclerLayout) page.recyclerView.addItemDecoration(GlassGroups(page.recyclerView, sky.backdrop))
    }

    fun dressCards(view: View, backdrop: Backdrop) {
        if (view.tag == GLASS) view.background = glass(view, backdrop)
        if (view is ViewGroup) view.children.forEach { dressCards(it, backdrop) }
    }
}
