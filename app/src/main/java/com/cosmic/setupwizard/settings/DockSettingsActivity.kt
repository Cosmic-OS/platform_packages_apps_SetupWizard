/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.setupwizard.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.cosmic.world.PhoneTheme
import com.cosmic.setupwizard.R
import com.cosmic.setupwizard.base.BaseSetupWizardActivity
import com.cosmic.setupwizard.util.SetupWizardUtils
import java.text.Collator
import kotlin.concurrent.thread

/** The apps at the bottom of every home screen. The launcher takes them over on its first start, and lets people change them later. */
class DockSettingsActivity : BaseSetupWizardActivity() {

    private class App(val component: ComponentName, val label: String, val icon: Drawable)

    private var apps = emptyList<App>()
    private var before = emptyList<ComponentName>()
    private val chosen = mutableListOf<ComponentName>()

    private lateinit var dock: LinearLayout
    private lateinit var grid: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!SetupWizardUtils.isPackageInstalled(this, LAUNCHER)) {
            finishAction(RESULT_OK)
            return
        }
        setDescriptionText(getString(R.string.dock_summary, PhoneTheme.DOCK_SIZE))
        dock = requireViewById(R.id.dock)
        grid = requireViewById(R.id.dock_apps)
        grid.layoutManager = GridLayoutManager(this, resources.getInteger(R.integer.dock_columns))
        grid.adapter = AppAdapter()
        grid.itemAnimator = null

        val kept = savedInstanceState?.getStringArrayList(CHOSEN)?.mapNotNull(ComponentName::unflattenFromString)
        thread {
            val found = findApps()
            val usual = usualApps(this)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps = found
                before = usual
                chosen.clear()
                chosen += (kept ?: askedBefore() ?: usual).filter { app -> found.any { it.component == app } }
                show()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (apps.isNotEmpty()) outState.putStringArrayList(CHOSEN, ArrayList(chosen.map { it.flattenToString() }))
    }

    /** What was chosen here before somebody went on and came back. */
    private fun askedBefore(): List<ComponentName>? =
        Settings.Secure.getString(contentResolver, PhoneTheme.DOCK_ASKED)
            ?.split(PhoneTheme.DOCK_SEPARATOR)
            ?.mapNotNull { ComponentName.unflattenFromString(it.substringBefore('#')) }
            ?.ifEmpty { null }

    private fun findApps(): List<App> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val order = Collator.getInstance()
        return packageManager
            .queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { App(it.activityInfo.componentName, it.loadLabel(packageManager).toString(), it.loadIcon(packageManager)) }
            .distinctBy { it.component }
            .sortedWith { a, b -> order.compare(a.label, b.label) }
    }

    private fun toggle(app: ComponentName) {
        if (!chosen.remove(app)) {
            if (chosen.size == PhoneTheme.DOCK_SIZE) {
                dock.announceForAccessibility(getString(R.string.dock_full))
                dock.animate().translationX(dock.resources.displayMetrics.density * 8).setDuration(60).withEndAction { dock.animate().translationX(0f).setDuration(160) }
                return
            }
            chosen += app
        }
        show()
    }

    private fun show() {
        for (i in 0 until PhoneTheme.DOCK_SIZE) {
            val place = dock.getChildAt(i) as? ImageView ?: newPlace()
            val app = chosen.getOrNull(i)?.let { wanted -> apps.first { it.component == wanted } }
            if (app == null) {
                place.setImageResource(R.drawable.dock_place)
                place.setOnClickListener(null)
                place.isClickable = false
                place.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            } else {
                place.setImageDrawable(app.icon.constantState?.newDrawable(resources) ?: app.icon)
                place.contentDescription = getString(R.string.dock_remove, app.label)
                place.setOnClickListener { toggle(app.component) }
                place.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            }
        }
        grid.adapter?.notifyDataSetChanged()
    }

    private fun newPlace(): ImageView {
        val height = resources.getDimensionPixelSize(R.dimen.dock_icon_size)
        return ImageView(this).also { dock.addView(it, LinearLayout.LayoutParams(0, height, 1f)) }
    }

    override fun onNextPressed() {
        if (apps.isNotEmpty()) {
            val me = Process.myUserHandle().identifier
            val asked = chosen.joinToString(PhoneTheme.DOCK_SEPARATOR) { "${it.flattenToString()}#$me" }
            val isKept = chosen.isEmpty() || chosen == before
            Settings.Secure.putString(contentResolver, PhoneTheme.DOCK_ASKED, if (isKept) PhoneTheme.DOCK_KEPT else asked)
        }
        super.onNextPressed()
    }

    private inner class AppAdapter : RecyclerView.Adapter<AppHolder>() {
        override fun getItemCount() = apps.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            AppHolder(LayoutInflater.from(parent.context).inflate(R.layout.dock_app, parent, false))

        override fun onBindViewHolder(holder: AppHolder, position: Int) {
            val app = apps[position]
            val place = chosen.indexOf(app.component)
            holder.icon.setImageDrawable(app.icon)
            holder.label.text = app.label
            holder.badge.visibility = if (place < 0) View.GONE else View.VISIBLE
            holder.badge.text = String.format("%d", place + 1)
            holder.itemView.isSelected = place >= 0
            holder.itemView.setOnClickListener { toggle(app.component) }
        }
    }

    private class AppHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.requireViewById(R.id.app_icon)
        val label: TextView = view.requireViewById(R.id.app_label)
        val badge: TextView = view.requireViewById(R.id.app_badge)
    }

    override val layoutResId = R.layout.setup_dock

    override val titleResId = R.string.dock_title

    override val iconResId = R.drawable.ic_dock

    companion object {
        private const val LAUNCHER = "com.android.launcher3"
        private const val CHOSEN = "chosen"

        /** What the launcher puts there by itself: whatever this phone uses to call, text, browse and take pictures. */
        private fun usualApps(context: Context): List<ComponentName> =
            listOf(
                    Intent(Intent.ACTION_DIAL),
                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                )
                .mapNotNull { intent ->
                    val app = context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
                    app?.let(context.packageManager::getLaunchIntentForPackage)?.component
                }
                .distinct()
    }
}
