package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.dg.precaldnp.R

/**
 * Adapter compacto para los selectores de V6.
 *
 * El Spinner va dentro de una caja con el fondo bg_input, así que la vista seleccionada
 * se dibuja transparente: si pintara su propio fondo taparía las esquinas redondeadas y
 * el borde de esa caja. El desplegable sí lleva fondo propio, porque flota sobre la pantalla.
 */
class LightSpinnerAdapter3250(
    context3250: Context,
    values3250: List<String>
) : ArrayAdapter<String>(
    context3250,
    android.R.layout.simple_spinner_dropdown_item,
    values3250
) {

    private val horizontalPadding3250 =
        (10 * context3250.resources.displayMetrics.density).toInt()

    private val verticalPadding3250 =
        (10 * context3250.resources.displayMetrics.density).toInt()

    override fun getView(
        position3250: Int,
        convertView3250: View?,
        parent3250: ViewGroup
    ): View = style3250(
        super.getView(position3250, convertView3250, parent3250),
        dropdown3250 = false
    )

    override fun getDropDownView(
        position3250: Int,
        convertView3250: View?,
        parent3250: ViewGroup
    ): View = style3250(
        super.getDropDownView(position3250, convertView3250, parent3250),
        dropdown3250 = true
    )

    private fun style3250(view3250: View, dropdown3250: Boolean): View {
        (view3250 as? TextView)?.apply {
            setTextColor(ContextCompat.getColor(context, R.color.md_on_surface))
            textSize = 15f
            if (dropdown3250) {
                setBackgroundColor(ContextCompat.getColor(context, R.color.md_surface))
                setPadding(
                    horizontalPadding3250,
                    verticalPadding3250,
                    horizontalPadding3250,
                    verticalPadding3250
                )
            } else {
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(horizontalPadding3250, 0, horizontalPadding3250, 0)
            }
        }
        return view3250
    }
}
