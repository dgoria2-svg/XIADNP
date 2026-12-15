package com.dg.precaldnp.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.R
import kotlin.math.*

/**
 * Editor manual del BOX, separado del pipeline automático.
 * Nunca mueve dos barras a la vez. No expone controles para deformar FIL.
 * En WorkMatch ambos BOX definen una sola pose y recalibran px/mm.
 */
@Suppress("DEPRECATION")
class ManualBoxActivity3250 : ComponentActivity() {
    companion object {
        const val EXTRA_SESSION_3250 = "manual_box_session_3250"
        const val EXTRA_ORIGINAL_RESULT_3250 = "manual_box_original_result_3250"
        const val EXTRA_FINAL_RESULT_3250 = "manual_box_final_result_3250"
        const val EXTRA_FINAL_URI_3250 = "manual_box_final_uri_3250"
        const val EXTRA_FINAL_SESSION_3250 = "manual_box_final_session_3250"
    }
    private lateinit var s3250: ManualBoxSession3250.Session3250
    private lateinit var initial3250: MeasurementResult
    private lateinit var screen3250: ManualBoxView3250
    private lateinit var status3250: TextView
    private lateinit var btnApply3250: Button
    private lateinit var btnOd3250: Button
    private lateinit var btnOi3250: Button
    private lateinit var btnPrevious3250: Button
    private lateinit var btnNext3250: Button
    private lateinit var arrowHint3250: TextView
    private val barButtons3250 = linkedMapOf<String,Button>()
    private val colorPhotoLazy3250 = lazy {
        val bytes3250=s3250.photoJpeg
        if(bytes3250.isEmpty()) null
        else BitmapFactory.decodeByteArray(bytes3250,0,bytes3250.size)
    }
    private val colorPhoto3250: Bitmap? by colorPhotoLazy3250
    private var selected3250 = "OD"
    private var bar3250 = "NASAL"
    private var running3250 = false
    private var curveMode=BoxCurve3250.Mode.OFF
    private val curveButtons=linkedMapOf<BoxCurve3250.Mode,Button>()
    private var curvePlan:org.json.JSONObject?=null
    private var curveInfo:TextView?=null
    private var curvePath:android.graphics.Path?=null
    private val curvePaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE}

    private fun selectCurve(mode:BoxCurve3250.Mode){
        if(running3250)return
        curveMode=mode
        // If the PRECAL archive finished after Face, only read this capture's token.
        if(mode==BoxCurve3250.Mode.DOME || mode==BoxCurve3250.Mode.CENTER)runCatching{
            val plan=curvePlan ?: return@runCatching
            if(plan.optDouble("angle",Double.NaN).isFinite() &&
                (mode==BoxCurve3250.Mode.CENTER || plan.optJSONObject("dome")!=null))return@runCatching
            val token=plan.opt("token") as? String ?: return@runCatching
            if(token.isBlank())return@runCatching
            val raw=getSharedPreferences(Video3dControlledWindow3250.PRECAL_RESULTS_PREFS3250,MODE_PRIVATE)
                .getString(Video3dControlledWindow3250.PRECAL_RESULTS_KEY_PREFIX3250+token,null)
                ?:return@runCatching
            val data=org.json.JSONObject(raw)
            BoxCurve3250.update(plan,data.optJSONObject("precalExperimentalPanorama"),data.optJSONObject("boxDome"))
        }.onFailure{android.util.Log.w("BOX_CURVE","Archive unavailable",it)}
        for((k,b) in curveButtons)styleManualButton3250(b,primary3250=k==mode)
        updateStatus3250()
        screen3250.invalidate()
    }

    private fun curvePreview(e:ManualBoxSession3250.Eye3250,base:WorkMaskMetricFrame3250,
                             frame:WorkMaskMetricFrame3250):String {
        val plan=curvePlan
        val mm=e.officialFilGlobal.map(base::toMm3250)
        val p=BoxCurve3250.project(mm,plan,e.side,curveMode)
            ?:return when{
                plan==null -> "Sin datos de barrido para esta sesión"
                !plan.optDouble("angle",Double.NaN).isFinite() -> when(plan.optString("sweepStatus")){
                    "PAPER_CONTROL_FAILED"->"Sin ángulo · faltan las dos cruces validadas"
                    "NO_SWEEP"->"Barrido pendiente o ausente · volvé a tocar la vista"
                    "BRIDGE_UNAVAILABLE"->"Sin ángulo · falta la referencia del puente"
                    else->"Sin ángulo bilateral · revisá el ZIP del barrido"
                }
                else -> when(val d=plan.optJSONObject("dome")){
                    null->"Sin cúpula en esta captura · verificá el ZIP de Precal"
                    else->when(d.optString("status")){
                        "NEED_TEN_TRACES"->"Cúpula · "+d.optInt("availablePoses")+" poses, "+d.optInt("views")+" trazados de 10 requeridos"
                        "INSUFFICIENT_EDGE_SPAN"->"Cúpula · falta cobertura en el borde del FIL"
                        "APEX_OUTSIDE_LENS"->"Cúpula · vértice fuera de la lente o bajo el papel"
                        else->"Cúpula sin ajuste válido · revisá el ZIP del barrido"
                    }
                }
            }
        curvePaint.color=when(curveMode){
            BoxCurve3250.Mode.FLAT->Color.WHITE
            BoxCurve3250.Mode.CENTER->0xffffa72f.toInt()
            else->0xffff62d3.toInt()
        }
        curvePath=android.graphics.Path().apply{
            p.mm.forEachIndexed{i,q->
                val v=frame.toGlobal3250(q)
                if(i==0)moveTo(v.x-e.ox,v.y-e.oy) else lineTo(v.x-e.ox,v.y-e.oy)
            }
            close()
        }
        fun fmt(v:Double)=String.format(java.util.Locale.getDefault(),"%.2f",v)
        val text="Ancho "+fmt(p.width)+" mm · ΔX vs plano "+fmt(p.maxDx)+" mm"
        if(curveMode==BoxCurve3250.Mode.FLAT)return "FIL plano · "+fmt(p.width)+" mm"
        val model=checkNotNull(plan)
        val angle=fmt(model.getDouble("angle"))+"°"
        if(curveMode==BoxCurve3250.Mode.CENTER)return "B4 centrada · "+angle+"\n"+text
        val d=model.getJSONObject("dome")
        val centered=checkNotNull(BoxCurve3250.project(mm,model,e.side,BoxCurve3250.Mode.CENTER))
        val diff=mm.indices.maxOf{abs(p.mm[it].x-centered.mm[it].x).toDouble()}
        return "B4 · Z est. "+fmt(d.getDouble("apexHeightMm"))+" mm · "+angle+" · "+d.optInt("support")+" pts"+
            "\nAncho "+fmt(p.width)+" mm · ΔX máx. vs C "+fmt(diff)+" mm"
    }

    private fun eye3250() = if(selected3250 == "OD") s3250.od else s3250.oi
    private fun dp3250(value3250:Int) =
        (value3250*resources.displayMetrics.density).roundToInt()
    private fun uiColor3250(colorRes3250:Int) = ContextCompat.getColor(this,colorRes3250)

    // Reuse the same palette and rounded button assets as the Results screens.
    // UI-only: no BOX coordinates, scale, FIL or gesture calculations are changed.
    private fun styleManualButton3250(button3250:Button, primary3250:Boolean=false,
                                      secondary3250:Boolean=false) {
        button3250.backgroundTintList=null
        button3250.setBackgroundResource(when {
            primary3250 -> R.drawable.btn_primary
            secondary3250 -> R.drawable.btn_secondary
            else -> R.drawable.btn_outline
        })
        button3250.setTextColor(uiColor3250(
            if(primary3250 || secondary3250) R.color.md_on_primary
            else R.color.md_primary_press
        ))
    }
    private fun makeButton3250(text:String, click:()->Unit):Button =
        Button(this).apply {
            this.text=text
            textSize=12.5f
            setAllCaps(false)
            isSingleLine=false
            maxLines=2
            minWidth=0
            minimumHeight=dp3250(48)
            setPadding(dp3250(6),0,dp3250(6),0)
            styleManualButton3250(this)
            setOnClickListener { click() }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val snapshot=intent.getStringExtra(EXTRA_SESSION_3250)
        val session=ManualBoxSession3250.load(snapshot)
        val original=if(Build.VERSION.SDK_INT>=33)
            intent.getParcelableExtra(EXTRA_ORIGINAL_RESULT_3250,MeasurementResult::class.java)
        else intent.getParcelableExtra(EXTRA_ORIGINAL_RESULT_3250)
        if(session==null || original==null) {
            android.widget.Toast.makeText(this,getString(com.dg.precaldnp.R.string.manual_composition_session_required),
                android.widget.Toast.LENGTH_LONG).show()
            finish()
            return
        }
        s3250=session
        initial3250=original
        // MONO: la pantalla empieza directamente en el unico ojo REAL.
        selected3250 = if (s3250.odReal) "OD" else "OI"

        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp3250(12),dp3250(8),dp3250(12),dp3250(8))
            setBackgroundColor(uiColor3250(R.color.md_primary_soft))
        }
        val title=TextView(this).apply {
            text=when {
                !s3250.odReal && s3250.oiReal -> getString(R.string.manual_title_oi_only)
                s3250.odReal && !s3250.oiReal -> getString(R.string.manual_title_od_only)
                else -> getString(R.string.manual_title_both)
            }
            textSize=18f
            typeface=android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL)
            gravity=android.view.Gravity.CENTER
            setTextColor(uiColor3250(R.color.md_primary_press))
            setPadding(dp3250(6),dp3250(6),dp3250(6),dp3250(10))
        }
        root.addView(title)
        val eyesRow=LinearLayout(this).apply {
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp3250(6),dp3250(6),dp3250(6),dp3250(6))
        }
        btnOd3250=makeButton3250(getString(R.string.manual_eye_od)){chooseEye3250("OD")}
        btnOi3250=makeButton3250(getString(R.string.manual_eye_oi)){chooseEye3250("OI")}
        eyesRow.addView(btnOd3250,LinearLayout.LayoutParams(0,-2,1f))
        eyesRow.addView(btnOi3250,LinearLayout.LayoutParams(0,-2,1f))
        root.addView(eyesRow,LinearLayout.LayoutParams(-1,-2).apply {
            bottomMargin=dp3250(8)
        })
        status3250=TextView(this).apply{
            textSize=14f
            setTextColor(uiColor3250(R.color.md_on_surface))
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp3250(12),dp3250(9),dp3250(12),dp3250(9))
        }
        root.addView(status3250,LinearLayout.LayoutParams(-1,-2).apply {
            bottomMargin=dp3250(8)
        })
        screen3250=ManualBoxView3250()
        val imageCard3250=android.widget.FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp3250(5),dp3250(5),dp3250(5),dp3250(5))
            addView(screen3250,android.widget.FrameLayout.LayoutParams(-1,-1))
        }
        root.addView(imageCard3250,LinearLayout.LayoutParams(-1,0,1f).apply {
            bottomMargin=dp3250(8)
        })
        // A bounded scrollable control tray guarantees access to every action
        // without pushing the optical canvas or navigation controls off screen.
        val controlsLayout3250=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp3250(8),dp3250(8),dp3250(8),dp3250(8))
        }
        val controlsScroll3250=android.widget.ScrollView(this).apply {
            isFillViewport=false
            isVerticalScrollBarEnabled=true
            setBackgroundResource(R.drawable.bg_card)
        }
        if(FacePoseReview3250.enabled(this)){
            curvePlan=session.boxTrial3250?.let{runCatching{org.json.JSONObject(it)}.getOrNull()}
            val modes=LinearLayout(this)
            for(mode in BoxCurve3250.Mode.values()){
                val button=makeButton3250(mode.label){selectCurve(mode)}
                styleManualButton3250(button,primary3250=mode==curveMode)
                curveButtons[mode]=button
                modes.addView(button,LinearLayout.LayoutParams(0,-2,1f))
            }
            controlsLayout3250.addView(modes)
            // Keep the canvas scale and viewport fixed when toggling layers.
            val info=TextView(this).apply{
                setLines(2)
                textSize=13f
                gravity=android.view.Gravity.CENTER
                setTextColor(uiColor3250(R.color.md_on_surface))
            }
            curveInfo=info
            controlsLayout3250.addView(info,LinearLayout.LayoutParams(-1,-2))
        }
        val rowBars=LinearLayout(this)
        listOf(
            "SUPERIOR" to R.string.manual_bar_top_short,
            "INFERIOR" to R.string.manual_bar_bottom_short,
            "NASAL" to R.string.manual_bar_nasal_short,
            "TEMPORAL" to R.string.manual_bar_temporal_short
        ).forEach { (name, labelRes) ->
            val button3250=makeButton3250(getString(labelRes)) {
                if(!running3250){bar3250=name;screen3250.invalidate();updateStatus3250()}
            }
            barButtons3250[name]=button3250
            rowBars.addView(button3250,LinearLayout.LayoutParams(0,-2,1f))
        }
        controlsLayout3250.addView(rowBars)

        // Flechas grandes: las barras verticales se mueven en X,
        // y las barras horizontales solamente en Y. Paso fino = 0,2 mm.
        val arrows3250=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            gravity=android.view.Gravity.CENTER_VERTICAL
        }
        btnPrevious3250=makeButton3250(getString(R.string.manual_arrow_left_symbol)){moveSelectedBar3250(-1f)}.apply{
            textSize=24f
            minHeight=(52f*resources.displayMetrics.density).roundToInt()
        }
        btnNext3250=makeButton3250(getString(R.string.manual_arrow_right_symbol)){moveSelectedBar3250(1f)}.apply{
            textSize=24f
            minHeight=(52f*resources.displayMetrics.density).roundToInt()
        }
        arrowHint3250=TextView(this).apply{
            text=getString(R.string.manual_step_per_tap)
            textSize=14f
            setTextColor(uiColor3250(R.color.md_on_surface))
            gravity=android.view.Gravity.CENTER
        }
        arrows3250.addView(btnPrevious3250,LinearLayout.LayoutParams(0,-2,1f))
        arrows3250.addView(arrowHint3250,LinearLayout.LayoutParams(0,-2,1.35f))
        arrows3250.addView(btnNext3250,LinearLayout.LayoutParams(0,-2,1f))
        controlsLayout3250.addView(arrows3250)

        val rowActions=LinearLayout(this)
        rowActions.addView(makeButton3250(getString(R.string.manual_restore_eye)){resetEye3250()},
            LinearLayout.LayoutParams(0,-2,1f))
        rowActions.addView(makeButton3250(getString(R.string.manual_confirm_eye)){
            validateEye3250()
        }.apply { styleManualButton3250(this,secondary3250=true) },
            LinearLayout.LayoutParams(0,-2,1f))
        controlsLayout3250.addView(rowActions)
        val rowEnd=LinearLayout(this)
        rowEnd.addView(makeButton3250(getString(R.string.manual_cancel)){setResult(RESULT_CANCELED);finish()},
            LinearLayout.LayoutParams(0,-2,1f))
        btnApply3250=makeButton3250(getString(R.string.manual_apply_recalculate)){
            apply3250()
        }.apply { styleManualButton3250(this,primary3250=true) }
        rowEnd.addView(btnApply3250,LinearLayout.LayoutParams(0,-2,1f))
        controlsLayout3250.addView(rowEnd)
        controlsScroll3250.addView(controlsLayout3250)
        val controlsHeight3250=(resources.displayMetrics.heightPixels*0.36f).roundToInt()
        root.addView(controlsScroll3250,LinearLayout.LayoutParams(-1,controlsHeight3250))
        setContentView(root)
        UiInsets3250.applySystemBarsPadding3250(root)
        updateStatus3250()
    }

    private fun chooseEye3250(side:String){
        if(running3250 || (side=="OD" && !s3250.odReal) ||
            (side=="OI" && !s3250.oiReal)) return
        selected3250=side
        bar3250="NASAL"
        screen3250.invalidate()
        updateStatus3250()
    }

    private fun isNasalRight3250(e:ManualBoxSession3250.Eye3250):Boolean {
        val dy=s3250.midB.y-s3250.midA.y
        val mid=if(abs(dy)>0.001f)
            s3250.midA.x+(e.pupil.y-s3250.midA.y)*
                (s3250.midB.x-s3250.midA.x)/dy
        else (s3250.midA.x+s3250.midB.x)*0.5f
        return mid>e.pupil.x
    }
    private fun selectedLimit3250(e:ManualBoxSession3250.Eye3250):String =
        when(bar3250){
            "SUPERIOR"->"TOP"
            "INFERIOR"->"BOTTOM"
            "NASAL"->if(isNasalRight3250(e))"RIGHT" else "LEFT"
            else->if(isNasalRight3250(e))"LEFT" else "RIGHT"
        }

    private fun barLabel3250():String = when(bar3250) {
        "SUPERIOR" -> getString(R.string.manual_bar_top)
        "INFERIOR" -> getString(R.string.manual_bar_bottom)
        "NASAL" -> getString(R.string.manual_bar_nasal)
        else -> getString(R.string.manual_bar_temporal)
    }

    private fun updateStatus3250(detail:String?=null) {
        val e3250=eye3250()
        val confirmation3250=when {
            !e3250.adjusted->when(if(e3250.side=="OD")initial3250.metricStatusOd3250
                else initial3250.metricStatusOi3250) {
                "OFFICIAL_VALID" -> getString(R.string.manual_status_automatic)
                "MIRRORED_RESCUE","MIRRORED_BRIDGE_ONLY" -> getString(R.string.manual_status_mirrored)
                else -> getString(R.string.manual_status_requires_adjust)
            }
            e3250.confirmed?.ok==true->getString(R.string.manual_status_confirmed)
            e3250.confirmed!=null->getString(R.string.manual_status_inconsistent)
            else->getString(R.string.manual_status_pending)
        }
        curvePath=null
        curveInfo?.text=if(curveMode==BoxCurve3250.Mode.OFF)"Vista de prueba · las medidas usan el FIL plano"
            else "Falta la pose del BOX"
        status3250.text=buildString {
            append(getString(R.string.manual_status_header_fmt,e3250.side,barLabel3250(),confirmation3250))
            ManualBoxSession3250.composition3250(s3250)?.let {pose->
                val base=s3250.metricFrame3250!!
                // Preview the same common transform used by recompute(). No edit is confirmed here.
                val preview=pose.frame3250.metrics3250(pose.od3250,pose.oi3250,
                    s3250.od.pupil,s3250.oi.pupil,s3250.odReal,s3250.oiReal,
                    s3250.midA,s3250.midB,s3250.pupilSource,emptyList(),"PREVIEW","MANUAL_BOX")
                val od=e3250.side=="OD"
                val dnp=if(od)preview.dnpOdMm else preview.dnpOiMm
                val height=if(od)preview.heightOdMm else preview.heightOiMm
                fun mm(x:Double)=if(x.isFinite())String.format(java.util.Locale.getDefault(),"%.2f mm",x) else "—"
                append("\n≈ "+getString(R.string.results_row_dnp)+" "+mm(dnp)+
                    "   ·   "+getString(R.string.results_row_height)+" "+mm(height))
                append("\n"+getString(R.string.manual_pose_fmt,
                    pose.frame3250.pxPerMmX3250/base.pxPerMmX3250,
                    pose.frame3250.pxPerMmY3250/base.pxPerMmY3250,
                    pose.frame3250.pxPerMmX3250,pose.frame3250.pxPerMmY3250))
                if(curveMode!=BoxCurve3250.Mode.OFF){
                    val summary=runCatching{curvePreview(e3250,base,pose.frame3250)}.getOrElse{
                        curvePath=null
                        "Sin proyección válida"
                    }
                    curveInfo?.text=summary
                }
            }
            if(detail!=null)append("\n"+detail)
        }

        val horizontalMovement3250=
            bar3250=="NASAL" || bar3250=="TEMPORAL"
        btnPrevious3250.text=if(horizontalMovement3250)getString(R.string.manual_arrow_left_symbol)
            else getString(R.string.manual_arrow_up_symbol)
        btnNext3250.text=if(horizontalMovement3250)getString(R.string.manual_arrow_right_symbol)
            else getString(R.string.manual_arrow_down_symbol)
        btnPrevious3250.contentDescription=
            if(horizontalMovement3250)getString(R.string.manual_move_left)
            else getString(R.string.manual_move_up)
        btnNext3250.contentDescription=
            if(horizontalMovement3250)getString(R.string.manual_move_right)
            else getString(R.string.manual_move_down)
        arrowHint3250.text=if(horizontalMovement3250)
            getString(R.string.manual_move_horizontal)
        else getString(R.string.manual_move_vertical)

        // The selected eye/bar is distinguishable without shrinking unreadable text.
        btnOd3250.setBackgroundResource(
            if(selected3250=="OD") R.drawable.bg_pill_od else R.drawable.btn_outline
        )
        btnOi3250.setBackgroundResource(
            if(selected3250=="OI") R.drawable.bg_pill_oi else R.drawable.btn_outline
        )
        barButtons3250.forEach { (name3250,button3250) ->
            button3250.setBackgroundResource(
                if(name3250==bar3250) R.drawable.bg_card_highlight
                else R.drawable.btn_outline
            )
            button3250.alpha=if(running3250)0.7f else 1f
            button3250.isEnabled=!running3250
        }
        btnPrevious3250.isEnabled=!running3250
        btnNext3250.isEnabled=!running3250
        btnApply3250.isEnabled=!running3250 &&
            (s3250.metricFrame3250!=null || s3250.od.adjusted || s3250.oi.adjusted)
        btnOd3250.isEnabled=!running3250 && s3250.odReal
        btnOi3250.isEnabled=!running3250 && s3250.oiReal
    }

    private fun setBox3250(
        eye3250:ManualBoxSession3250.Eye3250,
        next3250:ManualBoxSession3250.Box3250
    ) {
        if(next3250==eye3250.box)return
        eye3250.box=next3250
        eye3250.adjusted=next3250!=eye3250.autoBox
        eye3250.confirmed=null
        screen3250.invalidate()
        updateStatus3250()
    }

    private fun moveSelectedBar3250(direction3250:Float) {
        if(running3250)return
        val e3250=eye3250()
        // Un paso físico fijo, independiente de la densidad del display.
        // sourceScale conserva el px/mm de colocación del FIL en la IMAGEN.
        val pxPerMm3250=e3250.sourceScale
        if(!pxPerMm3250.isFinite() || pxPerMm3250<=0f) {
            updateStatus3250(getString(R.string.manual_error_invalid_scale))
            return
        }
        val deltaPx3250=direction3250*0.2f*pxPerMm3250
        val b3250=e3250.box
        val moved3250=when(selectedLimit3250(e3250)) {
            "LEFT"->b3250.copy(l=(b3250.l+deltaPx3250).coerceIn(0f,b3250.r-16f))
            "RIGHT"->b3250.copy(r=(b3250.r+deltaPx3250).coerceIn(b3250.l+16f,e3250.w.toFloat()))
            "TOP"->b3250.copy(t=(b3250.t+deltaPx3250).coerceIn(0f,b3250.b-16f))
            else->b3250.copy(b=(b3250.b+deltaPx3250).coerceIn(b3250.t+16f,e3250.h.toFloat()))
        }
        setBox3250(e3250,moved3250)
    }

    private fun resetEye3250(){
        if(running3250)return
        val e=eye3250()
        e.box=e.autoBox
        e.adjusted=false
        e.confirmed=null
        screen3250.invalidate()
        updateStatus3250(getString(R.string.manual_auto_restored))
    }
    private fun validateEye3250() {
        if(running3250)return
        val e=eye3250()
        if(!e.adjusted){
            updateStatus3250(getString(R.string.manual_auto_preserved))
            return
        }
        running3250=true
        updateStatus3250(getString(R.string.manual_validating))
        val checked=e.box
        val frozen=e.copy(box=checked)
        Thread {
            val fit=runCatching { ManualBoxSession3250.fit(s3250,frozen) }
                .getOrElse { ManualBoxSession3250.Fit3250(false,"Error: "+it.message) }
            runOnUiThread {
                running3250=false
                if(e.box==checked) e.confirmed=fit
                screen3250.invalidate()
                updateStatus3250(if(fit.ok)getString(R.string.manual_box_confirmed)
                    else getString(R.string.manual_adjustment_rejected))
            }
        }.start()
    }

    private fun apply3250() {
        if(running3250)return
        running3250=true
        updateStatus3250(getString(R.string.manual_recalculating))
        Thread {
            val result=runCatching {
                val corrected=ManualBoxSession3250.recompute(s3250,initial3250)
                    ?: error("No se pudo recalcular la geometría")
                val picture=exportComposite3250(corrected)
                    ?: error("No se pudo generar el resultado corregido")
                val session=ManualBoxSession3250.save(this,s3250)
                    ?:error("No se pudo conservar la edición")
                Triple(corrected.copy(annotatedPath=picture),picture,session)
            }
            runOnUiThread {
                running3250=false
                result.onSuccess { (r,uri,session) ->
                    setResult(RESULT_OK,Intent().apply{
                        putExtra(EXTRA_FINAL_RESULT_3250,r)
                        putExtra(EXTRA_FINAL_URI_3250,uri)
                        putExtra(EXTRA_FINAL_SESSION_3250,session)
                    })
                    finish()
                }.onFailure {
                    android.util.Log.e("MANUAL_BOX3250","apply_failed",it)
                    updateStatus3250(getString(R.string.manual_apply_failed))
                }
            }
        }.start()
    }

    private fun grayBitmap3250(e:ManualBoxSession3250.Eye3250):Bitmap {
        val px=IntArray(e.w*e.h){i->
            val g=e.gray[i].toInt() and 255
            Color.rgb(g,g,g)
        }
        return Bitmap.createBitmap(px,e.w,e.h,Bitmap.Config.ARGB_8888)
    }

    /** Extrae el ROI YA DEFINIDO en coordenadas globales, de la foto color original. */
    private fun colorRoiBitmap3250(e:ManualBoxSession3250.Eye3250):Bitmap {
        val photo3250=colorPhoto3250
        val left3250=e.ox-s3250.photoLeft
        val top3250=e.oy-s3250.photoTop
        if(photo3250!=null && !photo3250.isRecycled &&
            left3250>=0 && top3250>=0 &&
            left3250+e.w<=photo3250.width &&
            top3250+e.h<=photo3250.height
        ) {
            // Copia independiente: el editor puede reciclarla al cambiar de ojo.
            val roiBitmap3250=Bitmap.createBitmap(e.w,e.h,Bitmap.Config.ARGB_8888)
            Canvas(roiBitmap3250).drawBitmap(
                photo3250,
                android.graphics.Rect(
                    left3250,top3250,left3250+e.w,top3250+e.h
                ),
                android.graphics.Rect(0,0,e.w,e.h),
                null
            )
            return roiBitmap3250
        }
        // Compatibilidad con snapshots viejos, anteriores al recorte color.
        return grayBitmap3250(e)
    }

    /** Mismo render de la salida automática, con el contorno manual confirmado. */
    private fun exportComposite3250(corrected3250:MeasurementResult):String?=try {
        // originalPath apunta al PNG orientado que usó el pipeline automático.
        // No reconstruimos una foto desde tiles ni cambiamos coordenadas globales.
        val bitmap3250=contentResolver.openInputStream(
            Uri.parse(initial3250.originalPath)
        )?.use { BitmapFactory.decodeStream(it) }
            ?:error("No se pudo abrir la captura original")
        try {
            check(bitmap3250.width==s3250.imageW && bitmap3250.height==s3250.imageH) {
                "La captura original no coincide con la sesión manual"
            }
            fun placed3250(e3250:ManualBoxSession3250.Eye3250):List<PointF> =
                if(e3250.adjusted) e3250.confirmed!!.contour.map(e3250::global)
                else e3250.officialFilGlobal
            val composition3250=ManualBoxSession3250.composition3250(s3250)
            val od3250=composition3250?.od3250?:placed3250(s3250.od)
            val oi3250=composition3250?.oi3250?:placed3250(s3250.oi)
            // Use the SAME post-BOX nasal contacts already used for metrics.
            // The original session contacts belong to the automatic pose.
            val manualBridgeContacts3250=ManualBoxSession3250.nasalContactsFromPlaced3250(
                od3250,oi3250
            )
            val mid3250=DnpFacePipeline3250.Midline3250(
                s3250.midA,s3250.midB,"MANUAL_FROZEN",false
            )
            val yRef3250=(s3250.od.pupil.y+s3250.oi.pupil.y)*0.5f
            val pick3250=DnpFacePipeline3250.PupilPick(
                s3250.od.pupil,s3250.oi.pupil,s3250.odReal,s3250.oiReal,s3250.pupilSource
            )
            val pm3250=DnpFacePipeline3250.PupilsMidPack3250(
                s3250.od.pupil,s3250.oi.pupil,s3250.odReal,s3250.oiReal,
                s3250.odReal&&s3250.oiReal,mid3250,
                mid3250.xAt(yRef3250,s3250.imageW),yRef3250,
                s3250.od.pupil,s3250.oi.pupil,pick3250
            )
            val fit3250=DnpFacePipeline3250.FitPack3250(
                pxPerMmFaceD=corrected3250.pxPerMmFace3250,
                pxPerMmOd3250=corrected3250.pxPerMmOd3250.toFloat(),
                pxPerMmOi3250=corrected3250.pxPerMmOi3250.toFloat(),
                placedOdUsed=od3250,placedOiUsed=oi3250,
                finalBottomOdYpx3250=od3250.maxOf{it.y},
                finalBottomOiYpx3250=oi3250.maxOf{it.y},
                fitSourceOd3250=corrected3250.metricSourceOd3250,
                fitSourceOi3250=corrected3250.metricSourceOi3250,
                metricStatusOd3250=corrected3250.metricStatusOd3250,
                metricStatusOi3250=corrected3250.metricStatusOi3250,
                metricReasonOd3250=corrected3250.metricReasonOd3250,
                metricReasonOi3250=corrected3250.metricReasonOi3250,
                dbgPath3250=null
            )
            val metrics3250=composition3250?.frame3250?.metrics3250(
                od3250,oi3250,s3250.od.pupil,s3250.oi.pupil,s3250.odReal,s3250.oiReal,
                s3250.midA,s3250.midB,s3250.pupilSource,manualBridgeContacts3250,
                "MANUAL_EXPERIMENTAL_COMMON_POSE","MANUAL_BOX_COMMON_POSE_RECALIBRATED"
            ) ?: run {
                val rawMetrics3250=DnpFaceMetrics3250.computeMetricsFromDimensions3250(
                    imageW=s3250.imageW,imageH=s3250.imageH,pm=pm3250,fit=fit3250,
                    pupilSrc=s3250.pupilSource,
                    bridgeFit3250=fit3250.copy(pxPerMmOd3250=s3250.od.sourceScale,pxPerMmOi3250=s3250.oi.sourceScale)
                )
                val legacyMetrics3250=V10DepthPlaneZAudit3250.applyAuthorizedFactors3250(
                    baseline3250=rawMetrics3250,
                    factorZ3250=initial3250.metricZFactor3250
                )
                legacyMetrics3250
            }
            DnpResultsRoiRenderer3250.renderAndSaveFinalRois3250(
                ctx=this,stillBmp=bitmap3250,pm=pm3250,fit=fit3250,
                // Only the PHOTO bridge dimension uses the authorized fixed
                // Precal value; its placement follows the edited nasal FIL.
                metrics=metrics3250.copy(bridgeMm=corrected3250.puenteMm),orderId3250="manual",
                metricFrame3250=composition3250?.frame3250,
                bridgeContactsGlobal3250=manualBridgeContacts3250
            )
        } finally {
            bitmap3250.recycle()
        }
    }catch(t3250:Throwable){
        android.util.Log.e(
            "MANUAL_BOX3250","Could not render corrected result",t3250
        )
        null
    }

    override fun onDestroy() {
        if(::screen3250.isInitialized)screen3250.releaseBitmap3250()
        if(colorPhotoLazy3250.isInitialized())colorPhoto3250?.recycle()
        super.onDestroy()
    }

    private inner class ManualBoxView3250:View(this@ManualBoxActivity3250) {
        private var bmpEye:String?=null
        private var bmp:Bitmap?=null
        private val text=Paint(3).apply{color=Color.WHITE;textSize=14f}
        private val lineAuto=Paint(3).apply{
            color=Color.YELLOW;strokeWidth=1.4f;style=Paint.Style.STROKE
            pathEffect=android.graphics.DashPathEffect(floatArrayOf(6f,4f),0f)
        }
        private val lineEdited=Paint(3).apply{
            color=Color.GREEN;strokeWidth=2.5f;style=Paint.Style.STROKE
        }
        private val lineActive=Paint(3).apply{
            color=Color.CYAN;strokeWidth=3.2f;style=Paint.Style.STROKE
        }
        private var sx=1f
        private var tx=0f
        private var ty=0f
        private var dragging3250=false

        fun releaseBitmap3250(){
            bmp?.recycle()
            bmp=null
            bmpEye=null
        }

        override fun onDraw(c:Canvas){
            super.onDraw(c)
            val e=eye3250()
            if(bmpEye!=e.side){
                bmp?.recycle()
                bmp=colorRoiBitmap3250(e)
                bmpEye=e.side
            }
            val bitmap=bmp?:return
            c.drawColor(Color.BLACK)
            sx=min(width.toFloat()/e.w,height.toFloat()/e.h).coerceAtLeast(0.01f)
            tx=(width-e.w*sx)*0.5f
            ty=(height-e.h*sx)*0.5f
            c.save()
            c.translate(tx,ty)
            c.scale(sx,sx)
            c.drawBitmap(bitmap,0f,0f,null)
            // DISPLAY ONLY: visual photographic Y compensation belongs to
            // the manual BOX lines; its inverse never enters raw RGB metrics.
            val orig=ManualBoxSession3250.visualBox3250(e,e.autoBox)
            val box=ManualBoxSession3250.visualBox3250(e,e.box)
            c.drawRect(orig.l,orig.t,orig.r,orig.b,lineAuto)
            c.drawRect(box.l,box.t,box.r,box.b,lineEdited)
            val selected=selectedLimit3250(e)
            when(selected){
                "TOP"->c.drawLine(box.l,box.t,box.r,box.t,lineActive)
                "BOTTOM"->c.drawLine(box.l,box.b,box.r,box.b,lineActive)
                "LEFT"->c.drawLine(box.l,box.t,box.l,box.b,lineActive)
                else->c.drawLine(box.r,box.t,box.r,box.b,lineActive)
            }
            // Diagnostic paint only, independent of the touch bounds and metric contour.
            curvePath?.let{path->
                curvePaint.strokeWidth=dp3250(1).coerceAtLeast(1)/sx
                c.drawPath(path,curvePaint)
            }
            c.restore()
            c.drawText(getString(R.string.manual_drag_fmt,barLabel3250(),e.side),10f,23f,text)
        }

        override fun onTouchEvent(event:MotionEvent):Boolean {
            if(running3250)return true
            val e=eye3250()
            val x=((event.x-tx)/sx).coerceIn(0f,e.w.toFloat())
            val y=((event.y-ty)/sx).coerceIn(0f,e.h.toFloat())
            val b=ManualBoxSession3250.visualBox3250(e,e.box)
            val active=selectedLimit3250(e)
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    // Evita que la barra salte al tocar cualquier parte de la foto.
                    val distance=when(active){
                        "LEFT"->abs(x-b.l)
                        "RIGHT"->abs(x-b.r)
                        "TOP"->abs(y-b.t)
                        else->abs(y-b.b)
                    }
                    dragging3250=distance<=max(14f,25f/sx)
                    if(dragging3250) parent?.requestDisallowInterceptTouchEvent(true)
                    return dragging3250
                }
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
                    dragging3250=false
                    return true
                }
                MotionEvent.ACTION_MOVE->{
                    if(!dragging3250)return true
                }
                else->return true
            }
            val next=when(active){
                "LEFT"->b.copy(l=x.coerceIn(0f,b.r-16f))
                "RIGHT"->b.copy(r=x.coerceIn(b.l+16f,e.w.toFloat()))
                "TOP"->b.copy(t=y.coerceIn(0f,b.b-16f))
                else->b.copy(b=y.coerceIn(b.t+16f,e.h.toFloat()))
            }
            // Convert a visual drag back to the UNCOMPENSATED metric BOX.
            // Pure visualization offset never changes px/mm by itself.
            setBox3250(e,ManualBoxSession3250.metricBoxFromVisual3250(e,next))
            return true
        }
    }
}

