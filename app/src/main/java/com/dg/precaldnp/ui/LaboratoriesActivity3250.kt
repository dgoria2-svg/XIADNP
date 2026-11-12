package com.dg.precaldnp.ui

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import com.dg.precaldnp.R
import com.dg.precaldnp.ui.V6Style3250.applyBorderlessBackground3250
import com.dg.precaldnp.ui.V6Style3250.body3250
import com.dg.precaldnp.ui.V6Style3250.title3250

class LaboratoriesActivity3250 : ComponentActivity() {

    private lateinit var listContainer3250: LinearLayout
    private var labs3250 = mutableListOf<LaboratoryProfile3250>()

    private val onSurface3250: Int
        get() = ContextCompat.getColor(this, R.color.md_on_surface)
    private val muted3250: Int
        get() = ContextCompat.getColor(this, R.color.md_on_surface_muted)
    private val primary3250: Int
        get() = ContextCompat.getColor(this, R.color.md_primary)
    private val background3250: Int
        get() = ContextCompat.getColor(this, R.color.md_background)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        labs3250 = LaboratoryPrefs3250.loadLaboratories3250(this).toMutableList()
        val root3250 = buildContent3250()
        setContentView(root3250)
        UiInsets3250.applySystemBarsPadding3250(root3250)
        renderLabs3250()
    }

    private fun buildContent3250(): View {
        val root3250 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(background3250)
        }

        val scroll3250 = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
        }
        val content3250 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp3250(20), dp3250(20), dp3250(20), dp3250(12))
        }
        scroll3250.addView(content3250)
        root3250.addView(
            scroll3250,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        content3250.addView(title3250(this, getString(R.string.v6_my_laboratories)))

        content3250.addView(
            body3250(this, getString(R.string.v6_labs_help)),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(6) }
        )

        listContainer3250 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        content3250.addView(
            listContainer3250,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(18) }
        )

        content3250.addView(Button(this).apply {
            text = getString(R.string.v6_add_lab)
            isAllCaps = false
            textSize = 15f
            setTextColor(ContextCompat.getColor(context, R.color.md_on_primary))
            setBackgroundResource(R.drawable.btn_primary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp3250(52)
            ).apply { topMargin = dp3250(14) }
            setOnClickListener { showEditor3250(null) }
        })

        val bottomBar3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(background3250)
            setPadding(dp3250(20), dp3250(12), dp3250(20), dp3250(24))
        }
        bottomBar3250.addView(Button(this).apply {
            text = getString(R.string.common_back)
            isAllCaps = false
            textSize = 15f
            setTextColor(primary3250)
            setBackgroundResource(R.drawable.btn_outline)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp3250(52)))
        root3250.addView(bottomBar3250)

        return root3250
    }

    private fun renderLabs3250() {
        listContainer3250.removeAllViews()

        if (labs3250.isEmpty()) {
            listContainer3250.addView(
                body3250(this, getString(R.string.v6_no_labs)),
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            return
        }

        labs3250.forEachIndexed { index3250, lab3250 ->
            listContainer3250.addView(labRow3250(index3250, lab3250))
        }
    }

    private fun labRow3250(index3250: Int, lab3250: LaboratoryProfile3250): View {
        val row3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp3250(14), dp3250(8), dp3250(8), dp3250(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { if (index3250 > 0) topMargin = dp3250(10) }
        }

        val labelColumn3250 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        labelColumn3250.addView(TextView(this).apply {
            text = lab3250.name3250
            textSize = 15f
            setTextColor(onSurface3250)
        })
        labelColumn3250.addView(
            customerCodeText3250(
                getString(R.string.v6_customer_fmt, lab3250.customerCode3250)
            ),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(3) }
        )
        row3250.addView(
            labelColumn3250,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        row3250.addView(Button(this).apply {
            text = getString(R.string.v6_edit)
            isAllCaps = false
            textSize = 13.5f
            setTextColor(primary3250)
            minWidth = 0
            minimumWidth = 0
            setPadding(dp3250(10), 0, dp3250(10), 0)
            applyBorderlessBackground3250(this)
            setOnClickListener { showEditor3250(index3250) }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp3250(44)
        ))

        row3250.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_delete_24)
            setBackgroundColor(Color.TRANSPARENT)
            applyBorderlessBackground3250(this)
            contentDescription = getString(R.string.v6_delete)
            setOnClickListener { confirmDelete3250(index3250, lab3250) }
        }, LinearLayout.LayoutParams(dp3250(44), dp3250(44)))

        return row3250
    }

    private fun customerCodeText3250(text3250: String): TextView =
        TextView(this).apply {
            text = text3250
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(muted3250)
        }

    private fun confirmDelete3250(index3250: Int, lab3250: LaboratoryProfile3250) {
        AppDialog3250.show3250(
            this,
            title3250 = getString(R.string.v6_delete_lab_title),
            message3250 = getString(R.string.v6_delete_lab_message, lab3250.name3250),
            positiveText3250 = getString(R.string.v6_delete),
            destructive3250 = true
        ) {
            labs3250.removeAt(index3250)
            persistAndRender3250()
            true
        }
    }

    private fun showEditor3250(index3250: Int?) {
        LabEditorDialog3250.show3250(this, labs3250, index3250) { updated3250, _ ->
            labs3250 = updated3250.toMutableList()
            renderLabs3250()
        }
    }

    private fun persistAndRender3250() {
        LaboratoryPrefs3250.saveLaboratories3250(this, labs3250)
        renderLabs3250()
    }

    private fun dp3250(value3250: Int): Int = V6Style3250.dp3250(this, value3250.toFloat())
}
