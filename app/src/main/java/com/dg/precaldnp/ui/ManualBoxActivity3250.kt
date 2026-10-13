package com.dg.precaldnp.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
import com.dg.precaldnp.model.MeasurementResult
import java.io.File
import kotlin.math.*

/**
 * Editor manual del BOX, separado del pipeline automático.
 * Nunca mueve dos barras a la vez. No expone controles para deformar FIL.
 * Confirmar ejecuta la optimización de pose/escala contra #11.
 */
@Suppress("DEPRECATION")
class ManualBoxActivity3250 : ComponentActivity() {
    companion object {
        const val EXTRA_SESSION_3250 = "manual_box_session_3250"
        const val EXTRA_ORIGINAL_RESULT_3250 = "manual_box_original_result_3250"
        const val EXTRA_FINAL_RESULT_3250 = "manual_box_final_result_3250"
        const val EXTRA_FINAL_URI_3250 = "manual_box_final_uri_3250"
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

    private fun eye3250() = if(selected3250 == "OD") s3250.od else s3250.oi
    private fun makeButton3250(text:String, click:()->Unit):Button =
        Button(this).apply {
            this.text=text
            textSize=11f
            setPadding(2,0,2,0)
            setOnClickListener { click() }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val snapshot=intent.getStringExtra(EXTRA_SESSION_3250)
        val session=ManualBoxSession3250.load(snapshot)
        val original=if(Build.VERSION.SDK_INT>=33)
            intent.getParcelableExtra(EXTRA_ORIGINAL_RESULT_3250,MeasurementResult::class.java)
        else intent.getParcelableExtra(EXTRA_ORIGINAL_RESULT_3250)
        if(session==null || original==null) { finish(); return }
        s3250=session
        initial3250=original

        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(8,8,8,8)
        }
        val title=TextView(this).apply {
            text="AJUSTAR BOX · OD / OI"
            textSize=17f
            setPadding(6,7,6,7)
        }
        root.addView(title)
        val eyesRow=LinearLayout(this)
        btnOd3250=makeButton3250("OD · derecho"){chooseEye3250("OD")}
        btnOi3250=makeButton3250("OI · izquierdo"){chooseEye3250("OI")}
        eyesRow.addView(btnOd3250,LinearLayout.LayoutParams(0,-2,1f))
        eyesRow.addView(btnOi3250,LinearLayout.LayoutParams(0,-2,1f))
        root.addView(eyesRow)
        status3250=TextView(this).apply{
            textSize=15f
            setPadding(5,6,5,6)
        }
        root.addView(status3250)
        screen3250=ManualBoxView3250()
        root.addView(screen3250,LinearLayout.LayoutParams(-1,0,1f))
        val rowBars=LinearLayout(this)
        listOf("SUPERIOR","INFERIOR","NASAL","TEMPORAL").forEach { name ->
            val button3250=makeButton3250(name.take(3)) {
                if(!running3250){bar3250=name;screen3250.invalidate();updateStatus3250()}
            }
            barButtons3250[name]=button3250
            rowBars.addView(button3250,LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(rowBars)

        // Flechas grandes: las barras verticales se mueven en X,
        // y las barras horizontales solamente en Y. Paso fino = 0,2 mm.
        val arrows3250=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            gravity=android.view.Gravity.CENTER_VERTICAL
        }
        btnPrevious3250=makeButton3250("◀"){moveSelectedBar3250(-1f)}.apply{
            textSize=24f
            minHeight=(52f*resources.displayMetrics.density).roundToInt()
        }
        btnNext3250=makeButton3250("▶"){moveSelectedBar3250(1f)}.apply{
            textSize=24f
            minHeight=(52f*resources.displayMetrics.density).roundToInt()
        }
        arrowHint3250=TextView(this).apply{
            text="0,2 mm por toque"
            textSize=14f
            gravity=android.view.Gravity.CENTER
        }
        arrows3250.addView(btnPrevious3250,LinearLayout.LayoutParams(0,-2,1f))
        arrows3250.addView(arrowHint3250,LinearLayout.LayoutParams(0,-2,1.35f))
        arrows3250.addView(btnNext3250,LinearLayout.LayoutParams(0,-2,1f))
        root.addView(arrows3250)

        val rowActions=LinearLayout(this)
        rowActions.addView(makeButton3250("Restaurar ojo"){resetEye3250()},
            LinearLayout.LayoutParams(0,-2,1f))
        rowActions.addView(makeButton3250("Confirmar ojo"){validateEye3250()},
            LinearLayout.LayoutParams(0,-2,1f))
        root.addView(rowActions)
        val rowEnd=LinearLayout(this)
        rowEnd.addView(makeButton3250("Cancelar"){setResult(RESULT_CANCELED);finish()},
            LinearLayout.LayoutParams(0,-2,1f))
        btnApply3250=makeButton3250("Aplicar y recalcular"){apply3250()}
        rowEnd.addView(btnApply3250,LinearLayout.LayoutParams(0,-2,1f))
        root.addView(rowEnd)
        setContentView(root)
        updateStatus3250()
    }

    private fun chooseEye3250(side:String){
        if(running3250)return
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

    private fun updateStatus3250(detail:String?=null) {
        val e3250=eye3250()
        val confirmation3250=when {
            !e3250.adjusted->"BOX automático"
            e3250.confirmed?.ok==true->"Ajuste confirmado"
            e3250.confirmed!=null->"Ajuste inconsistente"
            else->"Pendiente de confirmar"
        }
        status3250.text=buildString {
            append(e3250.side+" · "+bar3250+" · "+confirmation3250)
            if(detail!=null)append("\n"+detail)
        }

        val horizontalMovement3250=
            bar3250=="NASAL" || bar3250=="TEMPORAL"
        btnPrevious3250.text=if(horizontalMovement3250)"◀" else "▲"
        btnNext3250.text=if(horizontalMovement3250)"▶" else "▼"
        btnPrevious3250.contentDescription=
            if(horizontalMovement3250)"Mover límite a la izquierda"
            else "Mover límite hacia arriba"
        btnNext3250.contentDescription=
            if(horizontalMovement3250)"Mover límite a la derecha"
            else "Mover límite hacia abajo"
        arrowHint3250.text=if(horizontalMovement3250)
            "Mover horizontal · 0,2 mm"
        else "Mover vertical · 0,2 mm"

        barButtons3250.forEach { (name3250,button3250) ->
            button3250.alpha=if(name3250==bar3250)1f else 0.55f
            button3250.isEnabled=!running3250
        }
        btnPrevious3250.isEnabled=!running3250
        btnNext3250.isEnabled=!running3250
        btnApply3250.isEnabled=!running3250 &&
            (s3250.od.adjusted || s3250.oi.adjusted) &&
            (!s3250.od.adjusted || s3250.od.confirmed?.ok==true) &&
            (!s3250.oi.adjusted || s3250.oi.confirmed?.ok==true)
        btnOd3250.isEnabled=!running3250
        btnOi3250.isEnabled=!running3250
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
        // sourceScale es px/mm de la IMAGEN (V9), no px/dp de Android.
        val pxPerMm3250=e3250.sourceScale
        if(!pxPerMm3250.isFinite() || pxPerMm3250<=0f) {
            updateStatus3250("No se puede mover: escala fotográfica inválida")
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
        updateStatus3250("BOX automático restaurado")
    }
    private fun validateEye3250() {
        if(running3250)return
        val e=eye3250()
        if(!e.adjusted){
            updateStatus3250("Este ojo conserva el cálculo automático")
            return
        }
        running3250=true
        updateStatus3250("Proyectando FIL en la misma pose, sin cobertura…")
        val checked=e.box
        val frozen=e.copy(box=checked)
        Thread {
            val fit=runCatching { ManualBoxSession3250.fit(s3250,frozen) }
                .getOrElse { ManualBoxSession3250.Fit3250(false,"Error: "+it.message) }
            runOnUiThread {
                running3250=false
                if(e.box==checked) e.confirmed=fit
                screen3250.invalidate()
                updateStatus3250(if(fit.ok) "FIL reescalado X/Y. Podés aplicar."
                    else "Ajuste rechazado: "+fit.reason)
            }
        }.start()
    }

    private fun apply3250() {
        if(running3250)return
        if((s3250.od.adjusted&&s3250.od.confirmed?.ok!=true) ||
            (s3250.oi.adjusted&&s3250.oi.confirmed?.ok!=true)) {
            updateStatus3250("Confirmar cada ojo corregido antes de aplicar")
            return
        }
        running3250=true
        updateStatus3250("Recalculando medidas oficiales…")
        Thread {
            val result=runCatching {
                val corrected=ManualBoxSession3250.recompute(s3250,initial3250)
                    ?: error("No se pudo recalcular la geometría")
                val picture=exportComposite3250()
                    ?: error("No se pudo generar el resultado corregido")
                Pair(corrected.copy(annotatedPath=picture),picture)
            }
            runOnUiThread {
                running3250=false
                result.onSuccess { (r,uri) ->
                    setResult(RESULT_OK,Intent().apply{
                        putExtra(EXTRA_FINAL_RESULT_3250,r)
                        putExtra(EXTRA_FINAL_URI_3250,uri)
                    })
                    finish()
                }.onFailure {
                    updateStatus3250("Sin aplicar: "+(it.message?:"error desconocido"))
                }
            }
        }.start()
    }

    private fun drawPath3250(
        canvas:Canvas,points:List<PointF>, paint:Paint,
        offsetX:Float=0f, offsetY:Float=0f
    ) {
        if(points.size<2)return
        val path=Path()
        path.moveTo(points.first().x+offsetX,points.first().y+offsetY)
        for(i in 1 until points.size)
            path.lineTo(points[i].x+offsetX,points[i].y+offsetY)
        path.close()
        canvas.drawPath(path,paint)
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

    /** Render corregido a color, usando los dos ROI existentes y Y global. */
    private fun exportComposite3250():String?=try {
        val eyes3250=listOf(s3250.od,s3250.oi).sortedBy{it.ox}
        val minGlobalY3250=min(s3250.od.oy,s3250.oi.oy)
        val maxGlobalY3250=max(
            s3250.od.oy+s3250.od.h,s3250.oi.oy+s3250.oi.h
        )
        val alignedHeight3250=maxGlobalY3250-minGlobalY3250
        val outWidth3250=eyes3250.sumOf{it.w}
        val outHeight3250=alignedHeight3250+76
        val topPadding3250=32f
        val bitmap3250=Bitmap.createBitmap(
            outWidth3250,outHeight3250,Bitmap.Config.ARGB_8888
        )
        val canvas3250=Canvas(bitmap3250)
        canvas3250.drawColor(Color.BLACK)
        val label3250=Paint(3).apply{color=Color.WHITE;textSize=17f}
        val contour3250=Paint(3).apply{
            color=Color.GREEN;style=Paint.Style.STROKE;strokeWidth=2.5f
        }
        val box3250=Paint(3).apply{
            color=Color.CYAN;style=Paint.Style.STROKE;strokeWidth=1.7f
        }
        val pupil3250=Paint(3).apply{color=Color.CYAN}
        canvas3250.drawText("DNPxIA · BOX corregido",10f,22f,label3250)

        var drawX3250=0f
        for(e3250 in eyes3250) {
            val roiBmp3250=colorRoiBitmap3250(e3250)
            val drawY3250=topPadding3250+e3250.oy-minGlobalY3250
            canvas3250.drawBitmap(roiBmp3250,drawX3250,drawY3250,null)
            roiBmp3250.recycle()

            canvas3250.save()
            canvas3250.translate(drawX3250,drawY3250)
            val points3250=if(e3250.adjusted)
                e3250.confirmed!!.contour
            else e3250.officialFilGlobal.map{
                PointF(it.x-e3250.ox,it.y-e3250.oy)
            }
            drawPath3250(canvas3250,points3250,contour3250)
            val b3250=e3250.box
            canvas3250.drawRect(
                b3250.l,b3250.t,b3250.r,b3250.b,box3250
            )
            canvas3250.drawCircle(
                e3250.pupil.x-e3250.ox,
                e3250.pupil.y-e3250.oy,4f,pupil3250
            )
            canvas3250.restore()

            canvas3250.drawText(
                e3250.side+if(e3250.adjusted)" · corregido" else " · automático",
                drawX3250+8f,alignedHeight3250+topPadding3250+25f,label3250
            )
            drawX3250+=e3250.w
        }

        // Conservamos una Y global común, sin simular nueva separación X.
        val pupilRefY3250=(s3250.od.pupil.y+s3250.oi.pupil.y)*0.5f
        val axisY3250=topPadding3250+pupilRefY3250-minGlobalY3250
        val axis3250=Paint(3).apply{
            color=Color.CYAN;alpha=100;strokeWidth=1f
        }
        canvas3250.drawLine(
            0f,axisY3250,outWidth3250.toFloat(),axisY3250,axis3250
        )

        val file3250=File.createTempFile(
            "dnp_manual_result_",".png",cacheDir
        )
        try {
            file3250.outputStream().use{out3250->
                check(bitmap3250.compress(
                    Bitmap.CompressFormat.PNG,100,out3250
                ))
            }
        } finally {
            bitmap3250.recycle()
        }
        Uri.fromFile(file3250).toString()
    }catch(t3250:Throwable){
        android.util.Log.e(
            "MANUAL_BOX3250","Could not export color corrected result",t3250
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
            val orig=e.autoBox
            val box=e.box
            c.drawRect(orig.l,orig.t,orig.r,orig.b,lineAuto)
            c.drawRect(box.l,box.t,box.r,box.b,lineEdited)
            val selected=selectedLimit3250(e)
            when(selected){
                "TOP"->c.drawLine(box.l,box.t,box.r,box.t,lineActive)
                "BOTTOM"->c.drawLine(box.l,box.b,box.r,box.b,lineActive)
                "LEFT"->c.drawLine(box.l,box.t,box.l,box.b,lineActive)
                else->c.drawLine(box.r,box.t,box.r,box.b,lineActive)
            }
            val old=e.officialFilGlobal.map{PointF(it.x-e.ox,it.y-e.oy)}
            drawPath3250(c,old,lineAuto)
            // Vista previa EN VIVO, sin esperar confirmación: exactamente los
            // 800 puntos visibles, en la pose actual y reescalados en X/Y.
            if(e.adjusted) {
                ManualBoxSession3250.projectCurrentBox3250(e)
                    ?.let{drawPath3250(c,it,lineEdited)}
            }
            c.drawCircle(e.pupil.x-e.ox,e.pupil.y-e.oy,4f,lineActive)
            c.restore()
            c.drawText("Arrastrar: "+bar3250+"  ·  "+e.side,10f,23f,text)
        }

        override fun onTouchEvent(event:MotionEvent):Boolean {
            if(running3250)return true
            val e=eye3250()
            val x=((event.x-tx)/sx).coerceIn(0f,e.w.toFloat())
            val y=((event.y-ty)/sx).coerceIn(0f,e.h.toFloat())
            val b=e.box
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
            setBox3250(e,next)
            return true
        }
    }
}
