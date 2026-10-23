package com.dg.precaldnp.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.dg.precaldnp.R
import com.dg.precaldnp.ui.V6Style3250.body3250
import com.dg.precaldnp.ui.V6Style3250.box3250
import com.dg.precaldnp.ui.V6Style3250.dp3250

/**
 * Diálogo con el estilo de la app: tarjeta redondeada, título, texto de apoyo y dos botones
 * de ancho completo (contorno + relleno). Reemplaza al AlertDialog del sistema, que en cada
 * fabricante se ve distinto y no respeta la paleta.
 */
object AppDialog3250 {

    /**
     * [onPositive] devuelve true para cerrar el diálogo; false lo deja abierto
     * (por ejemplo, cuando un campo no pasó la validación).
     * [negativeText3250] null = un solo botón. [onDismiss3250] corre siempre al cerrarse,
     * sea por el botón, atrás o tocando afuera.
     */
    fun show3250(
        context3250: Context,
        title3250: String,
        message3250: String? = null,
        body3250: View? = null,
        positiveText3250: String,
        negativeText3250: String? = context3250.getString(R.string.common_cancel),
        destructive3250: Boolean = false,
        onDismiss3250: (() -> Unit)? = null,
        onPositive3250: () -> Boolean
    ): Dialog {
        val dialog3250 = Dialog(context3250)
        if (onDismiss3250 != null) dialog3250.setOnDismissListener { onDismiss3250() }

        val card3250 = LinearLayout(context3250).apply {
            orientation = LinearLayout.VERTICAL
            background = box3250(
                context3250,
                ContextCompat.getColor(context3250, R.color.md_surface),
                ContextCompat.getColor(context3250, R.color.md_border),
                radiusDp3250 = 20f
            )
            setPadding(dp(context3250, 22), dp(context3250, 22), dp(context3250, 22), dp(context3250, 18))
        }

        card3250.addView(TextView(context3250).apply {
            text = title3250
            textSize = 19f
            setTextColor(ContextCompat.getColor(context3250, R.color.md_on_surface))
        })

        if (message3250 != null) {
            card3250.addView(
                body3250(context3250, message3250),
                wrapParams3250(context3250, topMarginDp3250 = 8)
            )
        }

        if (body3250 != null) {
            card3250.addView(body3250, wrapParams3250(context3250, topMarginDp3250 = 16))
        }

        val buttons3250 = LinearLayout(context3250).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        if (negativeText3250 != null) {
            buttons3250.addView(Button(context3250).apply {
                text = negativeText3250
                isAllCaps = false
                textSize = 15f
                setTextColor(ContextCompat.getColor(context3250, R.color.md_primary))
                setBackgroundResource(R.drawable.btn_outline)
                stateListAnimator = null
                setOnClickListener { dialog3250.dismiss() }
            }, LinearLayout.LayoutParams(0, dp(context3250, 48), 1f))
        }
        buttons3250.addView(Button(context3250).apply {
            text = positiveText3250
            isAllCaps = false
            textSize = 15f
            setTextColor(
                ContextCompat.getColor(
                    context3250,
                    if (destructive3250) R.color.md_on_error else R.color.md_on_primary
                )
            )
            setBackgroundResource(if (destructive3250) R.drawable.btn_danger else R.drawable.btn_primary)
            stateListAnimator = null
            setOnClickListener { if (onPositive3250()) dialog3250.dismiss() }
        }, LinearLayout.LayoutParams(0, dp(context3250, 48), 1f).apply {
            if (negativeText3250 != null) marginStart = dp(context3250, 10)
        })
        card3250.addView(buttons3250, wrapParams3250(context3250, topMarginDp3250 = 22))

        dialog3250.setContentView(card3250)
        dialog3250.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val screen3250 = context3250.resources.displayMetrics.widthPixels
            val width3250 = (screen3250 - dp(context3250, 40)).coerceAtMost(dp(context3250, 420))
            setLayout(width3250, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (body3250 != null) {
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }
        dialog3250.show()
        return dialog3250
    }

    private fun wrapParams3250(context3250: Context, topMarginDp3250: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(context3250, topMarginDp3250) }

    private fun dp(context3250: Context, value3250: Int): Int = dp3250(context3250, value3250.toFloat())
}
