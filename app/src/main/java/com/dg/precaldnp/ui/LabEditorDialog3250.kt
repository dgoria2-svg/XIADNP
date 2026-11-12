package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.dg.precaldnp.R
import com.dg.precaldnp.ui.V6Style3250.body3250
import com.dg.precaldnp.ui.V6Style3250.dp3250
import com.dg.precaldnp.ui.V6Style3250.sectionLabel3250

/**
 * Alta / edición de un laboratorio. Lo usan "Mis laboratorios" y "Completar datos"
 * (cuando todavía no hay ninguno cargado), así que la validación vive en un solo lugar.
 */
object LabEditorDialog3250 {

    /**
     * [index3250] null = alta. Al guardar persiste la lista y llama a [onSaved3250]
     * con la lista nueva y el laboratorio guardado.
     */
    fun show3250(
        context3250: Context,
        labs3250: List<LaboratoryProfile3250>,
        index3250: Int?,
        onSaved3250: (List<LaboratoryProfile3250>, LaboratoryProfile3250) -> Unit
    ) {
        val current3250 = index3250?.let { labs3250.getOrNull(it) }

        val name3250 = field3250(
            context3250,
            hint3250 = context3250.getString(R.string.v6_lab_name_example),
            value3250 = current3250?.name3250.orEmpty(),
            inputType3250 = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS,
            monospace3250 = false
        )
        val code3250 = field3250(
            context3250,
            hint3250 = "0",
            value3250 = current3250?.customerCode3250.orEmpty(),
            inputType3250 = InputType.TYPE_CLASS_TEXT,
            monospace3250 = true
        )

        val content3250 = LinearLayout(context3250).apply {
            orientation = LinearLayout.VERTICAL
        }
        content3250.addView(sectionLabel3250(context3250, context3250.getString(R.string.v6_lab_name_hint)))
        content3250.addView(name3250, params3250(context3250, topMarginDp3250 = 6))
        content3250.addView(
            sectionLabel3250(context3250, context3250.getString(R.string.v6_client_code_hint)),
            params3250(context3250, topMarginDp3250 = 16)
        )
        content3250.addView(code3250, params3250(context3250, topMarginDp3250 = 6))
        content3250.addView(
            body3250(context3250, context3250.getString(R.string.v6_client_code_help)).apply {
                textSize = 12.5f
            },
            params3250(context3250, topMarginDp3250 = 6)
        )

        AppDialog3250.show3250(
            context3250,
            title3250 = context3250.getString(
                if (current3250 == null) R.string.v6_add_lab_title else R.string.v6_edit_lab_title
            ),
            body3250 = content3250,
            positiveText3250 = context3250.getString(R.string.v6_save)
        ) {
            val cleanName3250 = name3250.text.toString().trim()
            val cleanCode3250 = code3250.text.toString().trim().ifEmpty { "0" }
            if (cleanName3250.isEmpty()) {
                name3250.error = context3250.getString(R.string.v6_name_required)
                return@show3250 false
            }
            val duplicate3250 = labs3250.indices.any { other3250 ->
                other3250 != index3250 && labs3250[other3250].name3250.equals(cleanName3250, ignoreCase = true)
            }
            if (duplicate3250) {
                name3250.error = context3250.getString(R.string.v6_duplicate_lab)
                return@show3250 false
            }

            val saved3250 = LaboratoryProfile3250(cleanName3250, cleanCode3250)
            val updated3250 = labs3250.toMutableList().apply {
                if (index3250 == null) add(saved3250) else set(index3250, saved3250)
            }
            LaboratoryPrefs3250.saveLaboratories3250(context3250, updated3250)
            onSaved3250(updated3250, saved3250)
            true
        }

        if (current3250 == null) name3250.requestFocus()
    }

    private fun field3250(
        context3250: Context,
        hint3250: String,
        value3250: String,
        inputType3250: Int,
        monospace3250: Boolean
    ): EditText = EditText(context3250).apply {
        setText(value3250)
        hint = hint3250
        setHintTextColor(ContextCompat.getColor(context3250, R.color.md_on_surface_muted))
        inputType = inputType3250
        setSingleLine(true)
        textSize = 15f
        if (monospace3250) typeface = Typeface.MONOSPACE
        setTextColor(ContextCompat.getColor(context3250, R.color.md_on_surface))
        setBackgroundResource(R.drawable.bg_input)
        minHeight = dp3250(context3250, 48f)
        setPadding(dp3250(context3250, 14f), 0, dp3250(context3250, 14f), 0)
    }

    private fun params3250(context3250: Context, topMarginDp3250: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp3250(context3250, topMarginDp3250.toFloat()) }
}
