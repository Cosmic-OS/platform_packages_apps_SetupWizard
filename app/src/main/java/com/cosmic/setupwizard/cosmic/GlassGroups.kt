/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.setupwizard.cosmic

import android.graphics.Canvas
import android.graphics.Rect
import androidx.recyclerview.widget.RecyclerView
import app.cosmic.glass.Backdrop
import app.cosmic.glass.GlassDrawable

/** One pane of glass behind each group of settings. Rows of a group stand close together, and groups apart. */
class GlassGroups(private val list: RecyclerView, private val backdrop: Backdrop) : RecyclerView.ItemDecoration() {
    private val panes = mutableListOf<GlassDrawable>()
    private val near = 6 * list.resources.displayMetrics.density
    private val group = Rect()

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        var count = 0
        group.setEmpty()
        for (i in 0 until parent.childCount) {
            val row = parent.getChildAt(i)
            // Headers and the room between groups have no background.
            if (row.background == null || row.height == 0) continue
            // Only the headings of groups may be of any height. They stand on the sky.
            if (row.minimumHeight == 0) {
                if (!group.isEmpty) pane(count++, canvas)
                continue
            }
            val top = row.top + row.translationY.toInt()
            if (!group.isEmpty && top - group.bottom > near) pane(count++, canvas)
            group.union(row.left, top, row.right, top + row.height)
        }
        if (!group.isEmpty) pane(count, canvas)
    }

    private fun pane(index: Int, canvas: Canvas) {
        if (index == panes.size) panes += CosmicLook.glass(list, backdrop)
        panes[index].bounds = group
        panes[index].draw(canvas)
        group.setEmpty()
    }
}
