package com.dg.precaldnp.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import kotlin.math.max

object UiInsets3250 {
    fun applySystemBarsPadding3250(
        root3250: View,
        applyTop3250: Boolean = true,
        applyBottom3250: Boolean = true,
        applyIme3250: Boolean = false
    ) {
        val left0 = root3250.paddingLeft
        val top0 = root3250.paddingTop
        val right0 = root3250.paddingRight
        val bottom0 = root3250.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root3250) { view3250, insets3250 ->
            val bars3250 = insets3250.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val imeBottom3250 = if (applyIme3250 &&
                insets3250.isVisible(WindowInsetsCompat.Type.ime())
            ) insets3250.getInsets(WindowInsetsCompat.Type.ime()).bottom else 0
            view3250.updatePadding(
                left = left0 + bars3250.left,
                top = top0 + if (applyTop3250) bars3250.top else 0,
                right = right0 + bars3250.right,
                bottom = bottom0 + if (applyBottom3250) max(bars3250.bottom, imeBottom3250) else 0
            )
            insets3250
        }
        ViewCompat.requestApplyInsets(root3250)
    }
}
