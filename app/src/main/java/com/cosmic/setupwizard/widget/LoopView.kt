/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.setupwizard.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.Animatable
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView

/** A picture that moves for as long as it is there. */
class LoopView(context: Context, attrs: AttributeSet?) : AppCompatImageView(context, attrs) {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (ValueAnimator.areAnimatorsEnabled()) (drawable as? Animatable)?.start()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        (drawable as? Animatable)?.stop()
    }
}
