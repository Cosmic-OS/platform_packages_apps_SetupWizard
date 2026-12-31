/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.setupwizard.settings

import android.app.UiModeManager
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.doOnLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView
import app.cosmic.world.World
import app.cosmic.world.Worlds
import com.cosmic.setupwizard.R
import com.cosmic.setupwizard.base.BaseSetupWizardActivity
import com.cosmic.setupwizard.cosmic.CosmicLook
import com.cosmic.setupwizard.cosmic.SkyView
import com.cosmic.setupwizard.util.updateCheckedIcons
import com.google.android.material.button.MaterialButtonToggleGroup
import kotlin.math.abs

/** One of our eight themes for the whole phone. The page itself wears whichever is in the middle. */
class ThemeSettingsActivity : BaseSetupWizardActivity() {

    private val uiModeManager by lazy { getSystemService(UiModeManager::class.java) }
    private val worlds = Worlds.all
    private val snap = LinearSnapHelper()

    private lateinit var sky: SkyView
    private lateinit var row: RecyclerView
    private lateinit var name: TextView
    private lateinit var note: TextView
    private var chosen = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setDescriptionText(getString(R.string.worlds_summary))
        name = requireViewById(R.id.world_name)
        note = requireViewById(R.id.world_note)
        row = requireViewById(R.id.worlds)
        name.typeface = CosmicLook.typeface(this)
        // They stand on every sky there is, some of them pale.
        for (text in listOf(name, note)) if (Color.luminance(text.currentTextColor) > 0.5f) text.setShadowLayer(7 * resources.displayMetrics.density, 0f, 0f, SHADE)

        chosen = worlds.indexOfFirst { it.id == CosmicLook.theme(this).world.id }
        // The page is made again when the phone's colors arrive, maybe while somebody is on the way to the next theme.
        val shown = savedInstanceState?.getInt(SHOWN, chosen) ?: chosen
        describe()
        setUpRow(shown)
        setUpMode()
    }

    override fun onSkyAdded(sky: SkyView) {
        this.sky = sky
        sky.hero = SkyView.NONE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(SHOWN, middle())
    }

    private fun setUpRow(shown: Int) {
        val manager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        row.layoutManager = manager
        row.adapter = PhoneAdapter()
        row.itemAnimator = null
        snap.attachToRecyclerView(row)
        row.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) = shapePhones()

                override fun onScrollStateChanged(view: RecyclerView, state: Int) {
                    if (state == RecyclerView.SCROLL_STATE_IDLE) choose(middle())
                }
            }
        )
        row.doOnLayout {
            // Room at both ends, so that the first and the last can stand in the middle.
            val phone = resources.getDimensionPixelSize(R.dimen.world_phone_width) + 2 * resources.getDimensionPixelSize(R.dimen.world_phone_gap)
            val side = (row.width - phone) / 2
            row.setPadding(side, 0, side, 0)
            row.post {
                manager.scrollToPositionWithOffset(shown, 0)
                row.post {
                    shapePhones()
                    choose(middle())
                }
            }
        }
    }

    private fun setUpMode() {
        val modes = requireViewById<MaterialButtonToggleGroup>(R.id.theme_mode_group)
        modes.check(if (CosmicLook.isPhoneDark(this)) R.id.mode_dark else R.id.mode_light)
        modes.updateCheckedIcons(R.drawable.ic_check)
        modes.addOnButtonCheckedListener { _, checkedId, checked ->
            if (!checked) return@addOnButtonCheckedListener
            modes.updateCheckedIcons(R.drawable.ic_check)
            uiModeManager.setNightModeActivated(checkedId == R.id.mode_dark)
        }
    }

    private fun middle(): Int =
        snap.findSnapView(row.layoutManager)?.let(row::getChildAdapterPosition)?.takeIf { it >= 0 } ?: chosen

    /** The phone in the middle stands in front of the others. */
    private fun shapePhones() {
        val centre = row.width / 2f
        for (i in 0 until row.childCount) {
            val phone = row.getChildAt(i)
            val away = (abs((phone.left + phone.right) / 2f - centre) / phone.width.coerceAtLeast(1)).coerceAtMost(1f)
            phone.scaleX = 1 - 0.12f * away
            phone.scaleY = 1 - 0.12f * away
            phone.alpha = 1 - 0.45f * away
        }
    }

    private fun choose(position: Int) {
        if (position == chosen) return
        chosen = position
        CosmicLook.wear(this, worlds[position])
        worn = CosmicLook.theme(this)
        sky.followTheme()
        for (i in 0 until row.childCount) row.getChildAt(i).run { isSelected = row.getChildAdapterPosition(this) == position }
        listOf(name, note).forEach { it.animate().alpha(0f).setDuration(FADE) }
        name.postDelayed({
            describe()
            listOf(name, note).forEach { it.animate().alpha(1f).setDuration(FADE) }
        }, FADE)
        // Text turns dark on a bright world. That makes the page again, so it comes last.
        CosmicLook.followSky(this)
    }

    private fun describe() {
        name.text = worlds[chosen].name
        note.setText(noteOf(worlds[chosen]))
    }

    private inner class PhoneAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = worlds.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.world_phone, parent, false)
            view.clipToOutline = true
            return object : RecyclerView.ViewHolder(view) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val world = worlds[position]
            (holder.itemView as ImageView).setImageResource(pictureOf(world))
            holder.itemView.contentDescription = "${world.name}. ${getString(noteOf(world))}"
            holder.itemView.isSelected = position == chosen
            holder.itemView.setOnClickListener { goTo(it) }
        }
    }

    private fun goTo(phone: View) {
        val way = snap.calculateDistanceToFinalSnap(row.layoutManager!!, phone) ?: return
        row.smoothScrollBy(way[0], 0)
    }

    override val layoutResId = R.layout.setup_theme

    override val titleResId = R.string.worlds_title

    override val iconResId = R.drawable.ic_palette

    companion object {
        private const val SHOWN = "shown"
        private const val FADE = 170L

        /** Behind pale text. */
        private const val SHADE = 0x8C000000.toInt()

        private fun pictureOf(world: World) =
            when (world.id) {
                "lyra" -> R.drawable.world_lyra
                "umbra" -> R.drawable.world_umbra
                "cassini" -> R.drawable.world_cassini
                "europa" -> R.drawable.world_europa
                "voyager" -> R.drawable.world_voyager
                "cygnus" -> R.drawable.world_cygnus
                "olympus" -> R.drawable.world_olympus
                else -> R.drawable.world_launchpad
            }

        private fun noteOf(world: World) =
            when (world.id) {
                "lyra" -> R.string.world_lyra_note
                "umbra" -> R.string.world_umbra_note
                "cassini" -> R.string.world_cassini_note
                "europa" -> R.string.world_europa_note
                "voyager" -> R.string.world_voyager_note
                "cygnus" -> R.string.world_cygnus_note
                "olympus" -> R.string.world_olympus_note
                else -> R.string.world_launchpad_note
            }
    }
}
