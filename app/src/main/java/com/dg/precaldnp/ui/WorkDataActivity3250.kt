package com.dg.precaldnp.ui

import android.content.Intent
import android.content.ClipData
import android.net.Uri
import android.util.Log
import android.os.Build
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.dg.precaldnp.R
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.ui.share.LaboratoryOrderExporter3250
import com.dg.precaldnp.ui.V6Style3250.applyBorderlessBackground3250
import com.dg.precaldnp.ui.V6Style3250.box3250
import com.dg.precaldnp.ui.V6Style3250.pill3250
import com.dg.precaldnp.ui.V6Style3250.body3250
import com.dg.precaldnp.ui.V6Style3250.sectionLabel3250
import com.dg.precaldnp.ui.V6Style3250.title3250
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class WorkDataActivity3250 : ComponentActivity() {

    companion object {
        const val EXTRA_SHAPE_FIL_3250 = "extra_shape_fil_3250"
        const val EXTRA_ORDER_NUMBER_3250 = "extra_order_number_3250"
        const val EXTRA_MEASUREMENT_3250 = "extra_final_measurement_3250"
        const val EXTRA_IMAGE_URI_3250 = "extra_final_image_3250"
        const val EXTRA_FLAT_FIL_3250 = "extra_flat_fil_text_3250"

        /** Hasta 2 enteros y 1 decimal, con punto o coma: "16", "16.1", "16,1". */
        private val BRIDGE_INPUT3250 = Regex("""^\d{0,2}([.,]\d?)?$""")
        private const val BRIDGE_MIN_MM3250 = 10.0
        private const val BRIDGE_MAX_MM3250 = 30.0
    }

    private lateinit var finalMeasurement3250: MeasurementResult
    private val odFields3250 = linkedMapOf<String, EditText>()
    private val oiFields3250 = linkedMapOf<String, EditText>()

    private lateinit var spLaboratory3250: Spinner
    private lateinit var tvCustomerCode3250: TextView
    private lateinit var spJob3250: Spinner
    private lateinit var spVision3250: Spinner
    private lateinit var spFrame3250: Spinner
    private lateinit var lens3250: EditText
    private lateinit var bridge3250: EditText
    private lateinit var scroll3250: ScrollView
    private lateinit var shareButton3250: Button
    private lateinit var prefillWarning3250: TextView
    private lateinit var prefillConfirmation3250: CheckBox
    private var requiresPrefillConfirmation3250: Boolean = false

    /** Se habilita compartir recién cuando el usuario bajó hasta el final una vez (y queda así). */
    private var reachedEnd3250 = false

    private lateinit var labPicker3250: View
    private lateinit var codeRow3250: View
    private lateinit var noLabs3250: View
    private var visibleLabs3250: List<LaboratoryProfile3250> = emptyList()

    private val onSurface3250: Int
        get() = ContextCompat.getColor(this, R.color.md_on_surface)
    private val muted3250: Int
        get() = ContextCompat.getColor(this, R.color.md_on_surface_muted)
    private val border3250: Int
        get() = ContextCompat.getColor(this, R.color.md_border)
    private val surface3250: Int
        get() = ContextCompat.getColor(this, R.color.md_surface)
    private val background3250: Int
        get() = ContextCompat.getColor(this, R.color.md_background)
    private val primary3250: Int
        get() = ContextCompat.getColor(this, R.color.md_primary)

    /** Azul = OD, turquesa = OI. Es codificación, no adorno: el óptico la lee de un vistazo. */
    private val odAccent3250: Int
        get() = ContextCompat.getColor(this, R.color.md_primary)
    private val oiAccent3250: Int
        get() = ContextCompat.getColor(this, R.color.md_secondary)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val final3250 = if (Build.VERSION.SDK_INT >= 33)
            intent.getParcelableExtra(EXTRA_MEASUREMENT_3250,MeasurementResult::class.java)
        else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_MEASUREMENT_3250)
        }
        if (final3250 == null) {
            Toast.makeText(this,R.string.v6_no_shape,Toast.LENGTH_LONG).show()
            finish()
            return
        }
        finalMeasurement3250=final3250
        val root3250 = buildContent3250()
        setContentView(root3250)
        UiInsets3250.applySystemBarsPadding3250(root3250,applyIme3250=true)
        prefillFromFinalMeasurement3250()
        restoreGeneralSelections3250()
        installGeneralPersistence3250()
    }

    override fun onResume() {
        super.onResume()
        if (::spLaboratory3250.isInitialized) refreshLaboratories3250()
    }

    private fun buildContent3250(): View {
        val root3250 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(background3250)
        }

        scroll3250 = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setOnScrollChangeListener { view3250, _, _, _, _ ->
                if (!view3250.canScrollVertically(1)) markReachedEnd3250()
            }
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

        content3250.addView(headerRow3250())
        content3250.addView(laboratorySection3250(), sectionParams3250())
        content3250.addView(jobSection3250(), sectionParams3250())
        content3250.addView(prescriptionSection3250(), sectionParams3250())

        root3250.addView(bottomBar3250())
        // Si todo entra en pantalla no hay nada que scrollear.
        scroll3250.post { if (!scroll3250.canScrollVertically(1)) markReachedEnd3250() }
        return root3250
    }

    private fun markReachedEnd3250() {
        if (reachedEnd3250) return
        reachedEnd3250 = true
        shareButton3250.alpha = 1f
    }

    /** Título + chip con el número de orden, para saber a qué trabajo pertenece la receta. */
    private fun headerRow3250(): View {
        val row3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row3250.addView(
            title3250(this, getString(R.string.v6_work_title)),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        val order3250 = intent.getStringExtra(EXTRA_ORDER_NUMBER_3250).orEmpty()
        if (order3250.isNotBlank()) {
            val chip3250 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = pill3250(
                    context,
                    ContextCompat.getColor(context, R.color.md_primary_soft)
                )
                setPadding(dp3250(11), dp3250(5), dp3250(11), dp3250(5))
            }
            chip3250.addView(TextView(this).apply {
                text = getString(R.string.v6_order_label)
                textSize = 11f
                isAllCaps = true
                letterSpacing = 0.03f
                setTextColor(muted3250)
            })
            chip3250.addView(TextView(this).apply {
                text = order3250
                textSize = 13f
                typeface = Typeface.MONOSPACE
                setTextColor(ContextCompat.getColor(context, R.color.md_primary_press))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp3250(6) })
            row3250.addView(chip3250)
        }
        return row3250
    }

    private fun laboratorySection3250(): View {
        val section3250 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        section3250.addView(sectionLabel3250(this, getString(R.string.v6_section_laboratory)))

        val card3250 = cardContainer3250().apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(8) }
        }

        spLaboratory3250 = Spinner(this)
        labPicker3250 = spinnerBox3250(spLaboratory3250)
        card3250.addView(
            labPicker3250,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp3250(48))
        )

        val codeRow3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(12) }
        }
        codeRow3250.addView(TextView(this).apply {
            text = getString(R.string.v6_client_code_hint)
            textSize = 13f
            setTextColor(muted3250)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        tvCustomerCode3250 = TextView(this).apply {
            text = "0"
            textSize = 14f
            typeface = Typeface.MONOSPACE
            setTextColor(onSurface3250)
        }
        codeRow3250.addView(tvCustomerCode3250)
        card3250.addView(codeRow3250)
        this.codeRow3250 = codeRow3250

        noLabs3250 = noLabsState3250()
        card3250.addView(noLabs3250)
        section3250.addView(card3250)

        val linkRow3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        linkRow3250.addView(Button(this).apply {
            text = getString(R.string.v6_my_laboratories)
            isAllCaps = false
            textSize = 13.5f
            setTextColor(primary3250)
            minWidth = 0
            minimumWidth = 0
            setPadding(dp3250(8), 0, dp3250(2), 0)
            applyBorderlessBackground3250(this)
            setOnClickListener {
                startActivity(Intent(this@WorkDataActivity3250, LaboratoriesActivity3250::class.java))
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp3250(44)))
        section3250.addView(linkRow3250)

        return section3250
    }

    /** Sin laboratorios cargados no hay código de cliente que mandar: se pide dar uno de alta. */
    private fun noLabsState3250(): View {
        val box3250 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        box3250.addView(body3250(this, getString(R.string.v6_no_labs_work)))
        box3250.addView(Button(this).apply {
            text = getString(R.string.v6_add_lab)
            isAllCaps = false
            textSize = 15f
            setTextColor(primary3250)
            setBackgroundResource(R.drawable.btn_outline)
            stateListAnimator = null
            setOnClickListener { addLaboratory3250(thenShare3250 = false) }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp3250(48)
        ).apply { topMargin = dp3250(12) })
        return box3250
    }

    private fun addLaboratory3250(thenShare3250: Boolean) {
        LabEditorDialog3250.show3250(
            this,
            LaboratoryPrefs3250.loadLaboratories3250(this),
            index3250 = null
        ) { _, saved3250 ->
            LaboratoryPrefs3250.saveLastLaboratory3250(this, saved3250.name3250)
            refreshLaboratories3250()
            if (thenShare3250) shareCurrentWork3250()
        }
    }

    private fun jobSection3250(): View {
        val section3250 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        section3250.addView(sectionLabel3250(this, getString(R.string.v6_job_label)))

        spJob3250 = spinner3250(jobLabels3250())
        spVision3250 = spinner3250(visionLabels3250())
        spFrame3250 = spinner3250(frameLabels3250())

        val card3250 = cardContainer3250().apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(8) }
        }
        card3250.addView(labelledSpinnerRow3250(getString(R.string.v6_job_label), spJob3250, 0))
        card3250.addView(labelledSpinnerRow3250(getString(R.string.v6_vision_label), spVision3250, 10))
        card3250.addView(labelledSpinnerRow3250(getString(R.string.v6_frame_label), spFrame3250, 10))
        card3250.addView(bridgeRow3250())
        section3250.addView(card3250)

        return section3250
    }

    private fun prescriptionSection3250(): View {
        val section3250 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val headerRow3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headerRow3250.addView(
            sectionLabel3250(this, getString(R.string.v6_section_prescription)),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        headerRow3250.addView(Button(this).apply {
            text = getString(R.string.v6_clear)
            isAllCaps = false
            textSize = 13f
            setTextColor(muted3250)
            minWidth = 0
            minimumWidth = 0
            setPadding(dp3250(8), 0, dp3250(2), 0)
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_delete_24, 0, 0, 0)
            compoundDrawablePadding = dp3250(4)
            compoundDrawableTintList = ColorStateList.valueOf(muted3250)
            applyBorderlessBackground3250(this)
            setOnClickListener { clearOpticalFields3250() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp3250(44)))
        section3250.addView(headerRow3250)

        val card3250 = cardContainer3250().apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(8) }
        }

        card3250.addView(sideHeaderRow3250())
        addNumericRow3250(card3250, getString(R.string.v6_sphere), "sphere", true)
        addNumericRow3250(card3250, getString(R.string.v6_cylinder), "cylinder", true)
        addNumericRow3250(card3250, getString(R.string.v6_axis), "axis", false)
        addNumericRow3250(card3250, getString(R.string.v6_prism), "prism", true)
        addNumericRow3250(card3250, getString(R.string.v6_base), "base", false)
        addNumericRow3250(card3250, getString(R.string.v6_add), "add", true)
        addNumericRow3250(card3250, getString(R.string.lab_dnp), "ipd", true)
        addNumericRow3250(card3250, getString(R.string.lab_ocht), "ocht", true)
        addNumericRow3250(card3250, getString(R.string.lab_seg_height), "segHeight", true)
        card3250.addView(body3250(this,getString(R.string.lab_auto_prefill_note)).apply {
            textSize=12f
        }, LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp3250(10) })
        prefillWarning3250 = body3250(this,getString(R.string.lab_prefill_missing)).apply {
            textSize=12.5f
            visibility=View.GONE
        }
        card3250.addView(prefillWarning3250,
            LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp3250(9) })
        prefillConfirmation3250 = CheckBox(this).apply {
            text=getString(R.string.lab_confirm_unverified)
            textSize=13f
            setTextColor(onSurface3250)
            isChecked=false
            visibility=View.GONE
        }
        card3250.addView(prefillConfirmation3250,
            LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp3250(7) })

        card3250.addView(View(this).apply {
            setBackgroundColor(border3250)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp3250(1).coerceAtLeast(1)
            ).apply {
                topMargin = dp3250(14)
                bottomMargin = dp3250(14)
            }
        })

        card3250.addView(sectionLabel3250(this, getString(R.string.v6_lens_label)))

        lens3250 = EditText(this).apply {
            hint = getString(R.string.v6_lens_hint)
            setHintTextColor(muted3250)
            setTextColor(onSurface3250)
            textSize = 15f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine(true)
            setBackgroundResource(R.drawable.bg_input)
            setPadding(dp3250(14), 0, dp3250(14), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp3250(48)
            ).apply { topMargin = dp3250(6) }
        }
        card3250.addView(lens3250)

        section3250.addView(card3250)
        return section3250
    }

    private fun bottomBar3250(): View {
        val bar3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(background3250)
            setPadding(dp3250(20), dp3250(12), dp3250(20), dp3250(24))
        }

        bar3250.addView(Button(this).apply {
            text = getString(R.string.common_back)
            isAllCaps = false
            textSize = 15f
            setTextColor(primary3250)
            setBackgroundResource(R.drawable.btn_outline)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, dp3250(52), 1f))

        shareButton3250 = Button(this).apply {
            text = getString(R.string.lab_share_oma_pdf)
            isAllCaps = false
            textSize = 15f
            setTextColor(ContextCompat.getColor(context, R.color.md_on_primary))
            setBackgroundResource(R.drawable.btn_primary)
            // Apagado pero tocable: un botón muerto no explica por qué no comparte.
            alpha = if (reachedEnd3250) 1f else 0.45f
            setOnClickListener { shareCurrentWork3250() }
        }
        bar3250.addView(
            shareButton3250,
            LinearLayout.LayoutParams(0, dp3250(52), 1.6f).apply { marginStart = dp3250(8) }
        )

        return bar3250
    }

    private fun shareCurrentWork3250() {
        if (!reachedEnd3250) {
            scroll3250.smoothScrollTo(0,scroll3250.getChildAt(0).height)
            Toast.makeText(this,R.string.v6_scroll_to_share,Toast.LENGTH_SHORT).show()
            return
        }
        if (visibleLabs3250.isEmpty()) {
            addLaboratory3250(thenShare3250=true)
            return
        }
        if(requiresPrefillConfirmation3250 && !prefillConfirmation3250.isChecked) {
            Toast.makeText(this,R.string.lab_confirm_required,Toast.LENGTH_LONG).show()
            scroll3250.smoothScrollTo(0,scroll3250.getChildAt(0).height)
            return
        }
        val draft3250=collectDraft3250() ?: return
        val order3250=intent.getStringExtra(EXTRA_ORDER_NUMBER_3250).orEmpty().trim()
        val fil3250=intent.getStringExtra(EXTRA_SHAPE_FIL_3250).orEmpty()
        if (!order3250.matches(Regex("^[0-9]+$")) || fil3250.isBlank()) {
            Toast.makeText(this,R.string.v6_no_shape,Toast.LENGTH_LONG).show()
            return
        }
        val files3250=runCatching {
            LaboratoryOrderExporter3250.export3250(
                this, finalMeasurement3250,draft3250,order3250,fil3250,
                intent.getStringExtra(EXTRA_FLAT_FIL_3250),
                intent.getStringExtra(EXTRA_IMAGE_URI_3250)?.let(Uri::parse)
            )
        }.getOrNull()
        if(files3250==null) {
            Toast.makeText(this,R.string.lab_export_error,Toast.LENGTH_LONG).show()
            return
        }
        persistCurrentGeneralSelections3250()
        val (omaFile3250,pdfFile3250)=files3250
        runCatching {
            val omaUri3250=FileProvider.getUriForFile(this,
                "${packageName}.fileprovider",omaFile3250)
            val pdfUri3250=FileProvider.getUriForFile(this,
                "${packageName}.fileprovider",pdfFile3250)
            val bundle3250=arrayListOf(omaUri3250,pdfUri3250)
            val clip3250=ClipData.newRawUri("laboratorio",omaUri3250).apply {
                addItem(ClipData.Item(pdfUri3250))
            }
            val share3250=Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type="*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM,bundle3250)
                putExtra(Intent.EXTRA_SUBJECT,getString(R.string.v6_share_subject,order3250))
                clipData=clip3250
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(share3250,
                getString(R.string.lab_share_oma_pdf)))
        }.onFailure {
            Toast.makeText(this,R.string.lab_export_error,Toast.LENGTH_LONG).show()
        }
    }

    // Read the exact numeric result displayed in ResultsActivity.
    // Experimental finite values remain explicitly unverified; missing (NaN)
    // and mirrored values never receive fabricated measurements.
    private fun prefillFromFinalMeasurement3250() {
        val prefill3250=LaboratoryMeasurementPrefill3250.from3250(finalMeasurement3250)
        fun set3250(side3250:Map<String,EditText>,key3250:String,value3250:Double?) {
            value3250?.let { side3250[key3250]?.setText(
                String.format(Locale.US,"%.2f",it)) }
        }
        set3250(odFields3250,"ipd",prefill3250.od3250.dnpMm3250)
        set3250(oiFields3250,"ipd",prefill3250.oi3250.dnpMm3250)
        set3250(odFields3250,"ocht",prefill3250.od3250.heightMm3250)
        set3250(oiFields3250,"ocht",prefill3250.oi3250.heightMm3250)
        Log.i("DNP_LAB_PREFILL3250",
            "odDnp=${prefill3250.od3250.dnpMm3250} oiDnp=${prefill3250.oi3250.dnpMm3250} " +
            "odHeight=${prefill3250.od3250.heightMm3250} oiHeight=${prefill3250.oi3250.heightMm3250} " +
            "odStatus=${finalMeasurement3250.metricStatusOd3250} " +
            "oiStatus=${finalMeasurement3250.metricStatusOi3250} " +
            "odSource=${finalMeasurement3250.metricSourceOd3250} " +
            "oiSource=${finalMeasurement3250.metricSourceOi3250} " +
            "provisional=${prefill3250.hasProvisional3250} missing=${prefill3250.hasMissing3250}")
        requiresPrefillConfirmation3250=prefill3250.hasProvisional3250
        val text3250=when {
            prefill3250.hasProvisional3250 && prefill3250.hasMissing3250 ->
                R.string.lab_prefill_provisional_and_missing
            prefill3250.hasProvisional3250 -> R.string.lab_prefill_provisional
            prefill3250.hasMissing3250 -> R.string.lab_prefill_missing
            else -> R.string.lab_prefill_verified
        }
        prefillWarning3250.setText(text3250)
        prefillWarning3250.visibility=View.VISIBLE
        prefillConfirmation3250.visibility=
            if(requiresPrefillConfirmation3250)View.VISIBLE else View.GONE
        prefillConfirmation3250.isChecked=false
        if(finalMeasurement3250.puenteNominalMm3250.isFinite() &&
            finalMeasurement3250.puenteNominalMm3250>0.0)
            bridge3250.setText(String.format(Locale.US,"%.0f",
                finalMeasurement3250.puenteNominalMm3250))
        bridge3250.isEnabled=false
    }

    private fun refreshLaboratories3250() {
        visibleLabs3250 = LaboratoryPrefs3250.loadLaboratories3250(this)
        val hasLabs3250 = visibleLabs3250.isNotEmpty()
        labPicker3250.visibility = if (hasLabs3250) View.VISIBLE else View.GONE
        codeRow3250.visibility = if (hasLabs3250) View.VISIBLE else View.GONE
        noLabs3250.visibility = if (hasLabs3250) View.GONE else View.VISIBLE
        spLaboratory3250.onItemSelectedListener = null
        spLaboratory3250.adapter = LightSpinnerAdapter3250(this, visibleLabs3250.map { it.name3250 })
        if (!hasLabs3250) return

        val savedName3250 = LaboratoryPrefs3250.lastLaboratoryName3250(this)
        spLaboratory3250.setSelection(
            LaboratoryProfile3250.indexOfName3250(visibleLabs3250, savedName3250),
            false
        )
        updateSelectedLaboratory3250()

        spLaboratory3250.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent3250: AdapterView<*>?, view3250: View?, position3250: Int, id3250: Long) {
                updateSelectedLaboratory3250()
            }
            override fun onNothingSelected(parent3250: AdapterView<*>?) = Unit
        }
    }

    private fun updateSelectedLaboratory3250() {
        val selected3250 = visibleLabs3250.getOrNull(spLaboratory3250.selectedItemPosition) ?: return
        tvCustomerCode3250.text = selected3250.customerCode3250
        LaboratoryPrefs3250.saveLastLaboratory3250(this, selected3250.name3250)
    }

    private fun restoreGeneralSelections3250() {
        spJob3250.setSelection(WorkDataDraft3250.jobTypes3250.indexOf(LaboratoryPrefs3250.savedJobType3250(this)).coerceAtLeast(0))
        spVision3250.setSelection(WorkDataDraft3250.visionTypes3250.indexOf(LaboratoryPrefs3250.savedVisionType3250(this)).coerceAtLeast(0))
        spFrame3250.setSelection(WorkDataDraft3250.frameTypes3250.indexOf(LaboratoryPrefs3250.savedFrameType3250(this)).coerceAtLeast(0))
    }

    private fun installGeneralPersistence3250() {
        val listener3250 = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent3250: AdapterView<*>?, view3250: View?, position3250: Int, id3250: Long) {
                persistCurrentGeneralSelections3250()
            }
            override fun onNothingSelected(parent3250: AdapterView<*>?) = Unit
        }
        spJob3250.onItemSelectedListener = listener3250
        spVision3250.onItemSelectedListener = listener3250
        spFrame3250.onItemSelectedListener = listener3250
    }

    private fun persistCurrentGeneralSelections3250() {
        LaboratoryPrefs3250.saveGeneralSelections3250(
            this,
            WorkDataDraft3250.jobTypes3250.getOrElse(spJob3250.selectedItemPosition) { JobType3250.LENSES_ONLY },
            WorkDataDraft3250.visionTypes3250.getOrElse(spVision3250.selectedItemPosition) { VisionType3250.SINGLE_VISION },
            WorkDataDraft3250.frameTypes3250.getOrElse(spFrame3250.selectedItemPosition) { FrameType3250.FULL_RIM }
        )
    }

    private fun clearOpticalFields3250() {
        odFields3250.filterKeys { it!="ipd" && it!="ocht" }.values.forEach { it.text.clear() }
        oiFields3250.filterKeys { it!="ipd" && it!="ocht" }.values.forEach { it.text.clear() }
        lens3250.text.clear()
    }

    // ===== piezas visuales =====

    private fun cardContainer3250(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_card)
        setPadding(dp3250(14), dp3250(14), dp3250(14), dp3250(14))
    }

    private fun sectionParams3250(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp3250(18) }

    /** Spinner dentro de una caja bg_input, con su propio chevron (el nativo se pierde al cambiar el fondo). */
    private fun spinnerBox3250(spinner3250: Spinner): View {
        val box3250 = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_input)
        }
        spinner3250.setBackgroundColor(Color.TRANSPARENT)
        spinner3250.setPadding(dp3250(4), 0, dp3250(32), 0)
        box3250.addView(
            spinner3250,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        box3250.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_chevron_down_24)
            imageTintList = ColorStateList.valueOf(muted3250)
            isClickable = false
            isFocusable = false
        }, FrameLayout.LayoutParams(
            dp3250(18),
            dp3250(18),
            Gravity.CENTER_VERTICAL or Gravity.END
        ).apply { marginEnd = dp3250(14) })
        return box3250
    }

    private fun labelledSpinnerRow3250(
        label3250: String,
        spinner3250: Spinner,
        topMarginDp3250: Int
    ): View {
        val row3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(topMarginDp3250) }
        }
        row3250.addView(TextView(this).apply {
            text = label3250
            textSize = 13f
            setTextColor(muted3250)
        }, LinearLayout.LayoutParams(dp3250(74), LinearLayout.LayoutParams.WRAP_CONTENT))
        row3250.addView(
            spinnerBox3250(spinner3250),
            LinearLayout.LayoutParams(0, dp3250(48), 1f)
        )
        return row3250
    }

    /** Puente en mm, un decimal (16.1). Va como DBL en el OMA; es obligatorio para compartir. */
    private fun bridgeRow3250(): View {
        val row3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(10) }
        }
        row3250.addView(TextView(this).apply {
            text = getString(R.string.lab_bridge_nominal)
            textSize = 13f
            setTextColor(muted3250)
        }, LinearLayout.LayoutParams(dp3250(74), LinearLayout.LayoutParams.WRAP_CONTENT))

        bridge3250 = EditText(this).apply {
            hint = getString(R.string.v6_bridge_hint)
            setHintTextColor(muted3250)
            setTextColor(onSurface3250)
            textSize = 15f
            typeface = Typeface.MONOSPACE
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine(true)
            setBackgroundResource(R.drawable.bg_input)
            setPadding(dp3250(14), 0, dp3250(14), 0)
            filters = arrayOf(InputFilter { source3250, start3250, end3250, dest3250, dstart3250, dend3250 ->
                val next3250 = dest3250.substring(0, dstart3250) +
                    source3250.subSequence(start3250, end3250) +
                    dest3250.substring(dend3250)
                if (BRIDGE_INPUT3250.matches(next3250)) null else ""
            })
        }
        row3250.addView(bridge3250, LinearLayout.LayoutParams(0, dp3250(48), 1f))
        return row3250
    }

    private fun spinner3250(values3250: List<String>): Spinner = Spinner(this).apply {
        adapter = LightSpinnerAdapter3250(this@WorkDataActivity3250, values3250)
    }

    /** Cabecera de la tabla: los chips OD/OI van oscurecidos porque el color pleno no contrasta sobre el fondo suave. */
    private fun sideHeaderRow3250(): View {
        val row3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row3250.addView(View(this), LinearLayout.LayoutParams(dp3250(62), 1))
        row3250.addView(
            sideChip3250(
                getString(R.string.v6_od),
                R.color.md_primary_soft,
                R.color.md_primary_press
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        row3250.addView(
            sideChip3250(
                getString(R.string.v6_oi),
                R.color.md_secondary_soft,
                R.color.md_secondary_dark
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        return row3250
    }

    private fun sideChip3250(text3250: String, fillRes3250: Int, textRes3250: Int): View {
        val holder3250 = FrameLayout(this)
        holder3250.addView(TextView(this).apply {
            text = text3250
            textSize = 12.5f
            letterSpacing = 0.03f
            setTextColor(ContextCompat.getColor(context, textRes3250))
            background = pill3250(context, ContextCompat.getColor(context, fillRes3250))
            setPadding(dp3250(14), dp3250(4), dp3250(14), dp3250(4))
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER_HORIZONTAL
        ))
        return holder3250
    }

    private fun addNumericRow3250(
        parent3250: LinearLayout,
        label3250: String,
        key3250: String,
        decimal3250: Boolean
    ) {
        val row3250 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp3250(8) }
        }
        row3250.addView(TextView(this).apply {
            text = label3250
            textSize = 12.5f
            letterSpacing = 0.03f
            setTextColor(muted3250)
        }, LinearLayout.LayoutParams(dp3250(62), LinearLayout.LayoutParams.WRAP_CONTENT))

        val od3250 = numericEdit3250(decimal3250, odAccent3250)
        val oi3250 = numericEdit3250(decimal3250, oiAccent3250)
        odFields3250[key3250] = od3250
        oiFields3250[key3250] = oi3250

        row3250.addView(od3250, LinearLayout.LayoutParams(0, dp3250(44), 1f))
        row3250.addView(
            oi3250,
            LinearLayout.LayoutParams(0, dp3250(44), 1f).apply { marginStart = dp3250(8) }
        )
        parent3250.addView(row3250)
    }

    private fun numericEdit3250(decimal3250: Boolean, accent3250: Int): EditText =
        EditText(this).apply {
            gravity = Gravity.CENTER
            textSize = 15f
            typeface = Typeface.MONOSPACE
            setTextColor(onSurface3250)
            setHintTextColor(muted3250)
            hint = getString(R.string.lab_optional_hint)
            background = box3250(
                context,
                surface3250,
                accent3250,
                V6Style3250.FIELD_RADIUS_DP3250,
                1.5f
            )
            inputType = if (decimal3250) {
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            } else {
                InputType.TYPE_CLASS_NUMBER
            }
            setSingleLine(true)
            setPadding(dp3250(2), 0, dp3250(2), 0)
        }

    private fun collectDraft3250(): WorkDataDraft3250? {
        // Empty means absent; a real 0 is sent only if the optician typed 0.
        fun d3250(side3250: Map<String, EditText>, key3250: String): Double? {
            val raw3250=side3250[key3250]?.text?.toString()?.trim()
                ?.replace(',','.')?.takeIf {it.isNotEmpty()} ?: return null
            return raw3250.toDoubleOrNull() ?: Double.NaN
        }
        fun i3250(side3250: Map<String, EditText>, key3250: String): Int? {
            val raw3250=side3250[key3250]?.text?.toString()?.trim()
                ?.takeIf {it.isNotEmpty()} ?: return null
            return raw3250.toIntOrNull() ?: Int.MIN_VALUE
        }

        fun base3250(side3250: Map<String, EditText>): Int? {
            val raw3250 = side3250["base"]?.text?.toString()?.trim().orEmpty()
            if (raw3250.isEmpty()) return null
            val value3250 = raw3250.toIntOrNull()
            if (value3250 == null || value3250 !in 0..359) {
                Toast.makeText(this, getString(R.string.v6_base_invalid), Toast.LENGTH_SHORT).show()
                return Int.MIN_VALUE
            }
            return value3250
        }

        val odBase3250 = base3250(odFields3250)
        if (odBase3250 == Int.MIN_VALUE) return null
        val oiBase3250 = base3250(oiFields3250)
        if (oiBase3250 == Int.MIN_VALUE) return null

        val odAxis3250 = i3250(odFields3250, "axis")
        val oiAxis3250 = i3250(oiFields3250, "axis")
        if ((odAxis3250!=null && odAxis3250 !in 0..180) ||
            (oiAxis3250!=null && oiAxis3250 !in 0..180)) {
            Toast.makeText(this, getString(R.string.v6_axis_invalid), Toast.LENGTH_SHORT).show()
            return null
        }

        val rxKeys3250=listOf("sphere","cylinder","prism","add")
        if((rxKeys3250.flatMap { key3250 ->
            listOfNotNull(d3250(odFields3250,key3250),
                d3250(oiFields3250,key3250)) }).any { !it.isFinite() }) {
            Toast.makeText(this,R.string.lab_measure_invalid,Toast.LENGTH_LONG).show()
            return null
        }
        val odCylinder3250=d3250(odFields3250,"cylinder")
        val oiCylinder3250=d3250(oiFields3250,"cylinder")
        if((odCylinder3250!=null && odCylinder3250!=0.0 && odAxis3250==null) ||
           (oiCylinder3250!=null && oiCylinder3250!=0.0 && oiAxis3250==null)) {
            Toast.makeText(this,R.string.v6_axis_invalid,Toast.LENGTH_LONG).show()
            return null
        }
        val odPrism3250=d3250(odFields3250,"prism")
        val oiPrism3250=d3250(oiFields3250,"prism")
        if((odPrism3250!=null && odPrism3250!=0.0 && odBase3250==null) ||
           (oiPrism3250!=null && oiPrism3250!=0.0 && oiBase3250==null)) {
            Toast.makeText(this,R.string.v6_base_invalid,Toast.LENGTH_LONG).show()
            return null
        }

        fun optionalMm3250(side3250:Map<String,EditText>,key3250:String):Double? {
            val raw3250=side3250[key3250]?.text?.toString()?.trim()
                ?.replace(',','.')?.takeIf { it.isNotBlank() } ?: return null
            val v3250=raw3250.toDoubleOrNull()
            return if(v3250!=null && v3250.isFinite() && v3250>0.0 && v3250<=100.0)
                v3250 else Double.NaN
        }
        val odIpd3250=optionalMm3250(odFields3250,"ipd")
        val oiIpd3250=optionalMm3250(oiFields3250,"ipd")
        val odOcht3250=optionalMm3250(odFields3250,"ocht")
        val oiOcht3250=optionalMm3250(oiFields3250,"ocht")
        val odSeg3250=optionalMm3250(odFields3250,"segHeight")
        val oiSeg3250=optionalMm3250(oiFields3250,"segHeight")
        if(listOfNotNull(odIpd3250,oiIpd3250,odOcht3250,oiOcht3250,
            odSeg3250,oiSeg3250).any { !it.isFinite() }) {
            Toast.makeText(this,R.string.lab_measure_invalid,Toast.LENGTH_LONG).show()
            return null
        }
        val bridgeRaw3250 = bridge3250.text.toString().trim().replace(',', '.')
        if (bridgeRaw3250.isEmpty()) {
            Toast.makeText(this, getString(R.string.v6_bridge_required), Toast.LENGTH_SHORT).show()
            focusBridge3250()
            return null
        }
        val bridgeMm3250 = bridgeRaw3250.toDoubleOrNull()
        if (bridgeMm3250 == null || bridgeMm3250 !in BRIDGE_MIN_MM3250..BRIDGE_MAX_MM3250) {
            Toast.makeText(this, getString(R.string.v6_bridge_invalid), Toast.LENGTH_SHORT).show()
            focusBridge3250()
            return null
        }

        val lab3250 = visibleLabs3250.getOrNull(spLaboratory3250.selectedItemPosition) ?: return null

        return WorkDataDraft3250(
            laboratoryName3250 = lab3250.name3250,
            customerCode3250 = lab3250.customerCode3250,
            jobType3250 = WorkDataDraft3250.jobTypes3250.getOrElse(spJob3250.selectedItemPosition) { JobType3250.LENSES_ONLY },
            visionType3250 = WorkDataDraft3250.visionTypes3250.getOrElse(spVision3250.selectedItemPosition) { VisionType3250.SINGLE_VISION },
            frameType3250 = WorkDataDraft3250.frameTypes3250.getOrElse(spFrame3250.selectedItemPosition) { FrameType3250.FULL_RIM },
            bridgeMm3250 = bridgeMm3250,
            odSphere3250 = d3250(odFields3250, "sphere"),
            odCylinder3250 = d3250(odFields3250, "cylinder"),
            odAxis3250 = odAxis3250,
            odPrism3250 = d3250(odFields3250, "prism"),
            odBaseDeg3250 = odBase3250,
            odAddDeg3250 = d3250(odFields3250, "add"),
            odIpdMm3250 = odIpd3250,
            odSegHeightMm3250 = odSeg3250,
            odOchtMm3250 = odOcht3250,
            oiSphere3250 = d3250(oiFields3250, "sphere"),
            oiCylinder3250 = d3250(oiFields3250, "cylinder"),
            oiAxis3250 = oiAxis3250,
            oiPrism3250 = d3250(oiFields3250, "prism"),
            oiBaseDeg3250 = oiBase3250,
            oiAddDeg3250 = d3250(oiFields3250, "add"),
            oiIpdMm3250 = oiIpd3250,
            oiSegHeightMm3250 = oiSeg3250,
            oiOchtMm3250 = oiOcht3250,
            lensDescription3250 = lens3250.text.toString().trim()
        )
    }

    private fun focusBridge3250() {
        bridge3250.requestFocus()
        scroll3250.post {
            val rect3250 = android.graphics.Rect()
            bridge3250.getDrawingRect(rect3250)
            scroll3250.offsetDescendantRectToMyCoords(bridge3250, rect3250)
            scroll3250.smoothScrollTo(0, (rect3250.top - dp3250(80)).coerceAtLeast(0))
        }
    }

    private fun jobLabels3250(): List<String> = listOf(
        getString(R.string.v6_job_lenses_only),
        getString(R.string.v6_job_with_frame)
    )

    private fun visionLabels3250(): List<String> = listOf(
        getString(R.string.v6_vision_single),
        getString(R.string.v6_vision_bifocal),
        getString(R.string.v6_vision_multifocal),
        getString(R.string.v6_vision_occupational)
    )

    private fun frameLabels3250(): List<String> = listOf(
        getString(R.string.v6_frame_full_rim),
        getString(R.string.v6_frame_grooved),
        getString(R.string.v6_frame_drilled),
        getString(R.string.v6_frame_safety)
    )

    private fun dp3250(value3250: Int): Int = V6Style3250.dp3250(this, value3250.toFloat())
}
