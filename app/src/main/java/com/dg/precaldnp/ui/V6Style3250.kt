package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.dg.precaldnp.R

/**
 * Piezas visuales compartidas por las pantallas de V6 (datos de trabajo y laboratorios),
 * que se arman por código y no por layout XML.
 *
 * Replica el mismo vocabulario que usan las pantallas XML del rediseño: tarjetas de 14dp
 * con borde md_border, campos de 12dp, títulos de 21sp y etiquetas de sección de 12.5sp
 * en mayúsculas. Así las dos familias de pantallas se ven iguales sin duplicar valores.
 */
object V6Style3250 {

    const val CARD_RADIUS_DP3250 = 14f
    const val INPUT_RADIUS_DP3250 = 12f
    const val FIELD_RADIUS_DP3250 = 10f

    fun dp3250(context3250: Context, value3250: Float): Int =
        (value3250 * context3250.resources.displayMetrics.density).toInt()

    /** Caja rellena con borde, como bg_card / bg_input pero con color de borde variable. */
    fun box3250(
        context3250: Context,
        fill3250: Int,
        stroke3250: Int,
        radiusDp3250: Float,
        strokeDp3250: Float = 1f
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fill3250)
        cornerRadius = radiusDp3250 * context3250.resources.displayMetrics.density
        setStroke(dp3250(context3250, strokeDp3250).coerceAtLeast(1), stroke3250)
    }

    /** Píldora (chip) rellena, opcionalmente con borde. */
    fun pill3250(
        context3250: Context,
        fill3250: Int,
        stroke3250: Int? = null
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fill3250)
        cornerRadius = 999f
        if (stroke3250 != null) setStroke(dp3250(context3250, 1f).coerceAtLeast(1), stroke3250)
    }

    /** Fondo con ripple sin borde, para acciones de texto dentro de una fila. */
    fun applyBorderlessBackground3250(view3250: View) {
        val value3250 = TypedValue()
        val resolved3250 = view3250.context.theme.resolveAttribute(
            android.R.attr.selectableItemBackgroundBorderless,
            value3250,
            true
        )
        if (resolved3250 && value3250.resourceId != 0) {
            view3250.setBackgroundResource(value3250.resourceId)
        }
    }

    /** Título de pantalla: 21sp, peso normal, igual que las pantallas XML. */
    fun title3250(context3250: Context, text3250: String): TextView =
        TextView(context3250).apply {
            text = text3250
            textSize = 21f
            setTextColor(ContextCompat.getColor(context3250, R.color.md_on_surface))
        }

    /** Etiqueta de sección: 12.5sp, mayúsculas, con el mismo tracking que TextAppearance.Label. */
    fun sectionLabel3250(context3250: Context, text3250: String): TextView =
        TextView(context3250).apply {
            text = text3250
            textSize = 12.5f
            isAllCaps = true
            letterSpacing = 0.03f
            setTextColor(ContextCompat.getColor(context3250, R.color.md_on_surface_muted))
        }

    /** Texto de apoyo: 14.5sp con el mismo interlineado que los pasos de Instrucciones. */
    fun body3250(context3250: Context, text3250: String): TextView =
        TextView(context3250).apply {
            text = text3250
            textSize = 14.5f
            setLineSpacing(0f, 1.35f)
            setTextColor(ContextCompat.getColor(context3250, R.color.md_on_surface_muted))
        }
}
