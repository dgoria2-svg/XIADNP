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
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.dg.precaldnp.model.MeasurementResult
import java.io.File
import java.util.Locale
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
    private lateinit var btnMinus3250: Button
    private lateinit var btnPlus3250: Button
    private val arrowHandler3250 = Handler(Looper.getMainLooper())
    private var arrowRepeat3250: Runnable? = null
    // Foto COLOR única, cubre OD/OI y el puente; solo para el render.
    private val colorFace3250: Bitmap? by lazy {
        s3250.photoJpeg.takeIf { it.isNotEmpty() }?.let {
            BitmapFactory.decodeByteArray(it,0,it.size)
        }
    }
    private var selected3250 = "OD"
    private var bar3250 = "NASAL"
    private var running3250 = false

    private fun eye3250() = if(selected3250 == "OD") s3250.od else s3250.oi
    private fun fmt3250(n:Float) = if(n.isFinite())
        String.format(Locale.US,"%.2f",n) else "-"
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
            text="AJUSTAR LÍMITES · BOX fijo · evidencia #11"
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
            textSize=12f
            setPadding(5,6,5,6)
        }
        root.addView(status3250)
        screen3250=ManualBoxView3250()
        root.addView(screen3250,LinearLayout.LayoutParams(-1,0,1f))
        val rowBars=LinearLayout(this)
        listOf("SUPERIOR","INFERIOR","NASAL","TEMPORAL").forEach { name ->
            rowBars.addView(makeButton3250(name.take(3)) {
                if(!running3250){
                    stopArrowRepeat3250()
                    bar3250=name
                    screen3250.invalidate()
                    updateStatus3250()
                }
            },LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(rowBars)

        // Flechas de precisión: las barras verticales se desplazan en X,
        // las horizontales en Y, siempre de a 1 píxel por pulsación.
        val rowArrows3250=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=android.view.Gravity.CENTER
        }
        btnMinus3250=arrowButton3250(-1)
        btnPlus3250=arrowButton3250(+1)
        rowArrows3250.addView(btnMinus3250,
            LinearLayout.LayoutParams(0,64.dp3250(),1f))
        rowArrows3250.addView(btnPlus3250,
            LinearLayout.LayoutParams(0,64.dp3250(),1f))
        root.addView(rowArrows3250)

        val rowActions=LinearLayout(this)
        rowActions.addView(makeButton3250("Restaurar ojo"){resetEye3250()},
            LinearLayout.LayoutParams(0,-2,1f))
        rowActions.addView(makeButton3250("Validar ojo"){validateEye3250()},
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

    private fun Int.dp3250():Int =
        (this*resources.displayMetrics.density).roundToInt()

    private fun stopArrowRepeat3250() {
        arrowRepeat3250?.let { arrowHandler3250.removeCallbacks(it) }
        arrowRepeat3250=null
    }

    @Suppress("ClickableViewAccessibility")
    private fun arrowButton3250(direction3250:Int):Button =
        makeButton3250(if(direction3250<0)"◀" else "▶") {
            moveSelectedBar3250(direction3250)
        }.apply {
            textSize=27f
            contentDescription=if(direction3250<0)
                "Mover límite un píxel hacia la izquierda o arriba"
            else "Mover límite un píxel hacia la derecha o abajo"
            setOnTouchListener { _,event3250 ->
                when(event3250.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if(!running3250) {
                            moveSelectedBar3250(direction3250)
                            stopArrowRepeat3250()
                            val repeat3250=object:Runnable {
                                override fun run() {
                                    if(!running3250) {
                                        moveSelectedBar3250(direction3250)
                                        arrowHandler3250.postDelayed(this,90L)
                                    }
                                }
                            }
                            arrowRepeat3250=repeat3250
                            arrowHandler3250.postDelayed(repeat3250,420L)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> {
                        stopArrowRepeat3250()
                        true
                    }
                    else->true
                }
            }
        }

    private fun moveSelectedBar3250(direction3250:Int) {
        if(running3250)return
        val e3250=eye3250()
        val b3250=e3250.box
        val step3250=direction3250.toFloat()
        val next3250=when(selectedLimit3250(e3250)) {
            "LEFT"->b3250.copy(l=(b3250.l+step3250)
                .coerceIn(0f,b3250.r-16f))
            "RIGHT"->b3250.copy(r=(b3250.r+step3250)
                .coerceIn(b3250.l+16f,e3250.w.toFloat()))
            "TOP"->b3250.copy(t=(b3250.t+step3250)
                .coerceIn(0f,b3250.b-16f))
            else->b3250.copy(b=(b3250.b+step3250)
                .coerceIn(b3250.t+16f,e3250.h.toFloat()))
        }
        if(next3250!=b3250) {
            e3250.box=next3250
            e3250.adjusted=next3250!=e3250.autoBox
            e3250.confirmed=null // el ajuste previo ya no es válido
            screen3250.invalidate()
            updateStatus3250()
        }
    }

    override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean {
        if(!::s3250.isInitialized)return super.onKeyDown(keyCode,event)
        val vertical3250=selectedLimit3250(eye3250()) in listOf("LEFT","RIGHT")
        val direction3250=when(keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT->if(vertical3250)-1 else 0
            KeyEvent.KEYCODE_DPAD_RIGHT->if(vertical3250)+1 else 0
            KeyEvent.KEYCODE_DPAD_UP->if(!vertical3250)-1 else 0
            KeyEvent.KEYCODE_DPAD_DOWN->if(!vertical3250)+1 else 0
            else->0
        }
        if(direction3250!=0) {
            moveSelectedBar3250(direction3250)
            return true
        }
        return super.onKeyDown(keyCode,event)
    }

    override fun onDestroy() {
        stopArrowRepeat3250()
        if(::s3250.isInitialized)colorFace3250?.recycle()
        super.onDestroy()
    }

    private fun chooseEye3250(side:String){
        if(running3250)return
        stopArrowRepeat3250()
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
        // Usuario: en la pantalla de corrección no mostrar ninguna métrica.
        status3250.text=buildString {
            append(e3250.side+" · "+bar3250.lowercase().replaceFirstChar{it.uppercase()})
            append(" · "+when {
                e3250.confirmed?.ok==true -> "Calce validado"
                e3250.confirmed!=null -> "No validado"
                e3250.adjusted -> "Pendiente de validar"
                else -> "Sin cambios"
            })
            if(detail!=null)append("\n"+detail)
        }
        val vertical3250=selectedLimit3250(e3250) in listOf("LEFT","RIGHT")
        btnMinus3250.text=if(vertical3250)"◀" else "▲"
        btnPlus3250.text=if(vertical3250)"▶" else "▼"
        btnMinus3250.isEnabled=!running3250
        btnPlus3250.isEnabled=!running3250
        btnApply3250.isEnabled=!running3250 &&
            (s3250.od.adjusted || s3250.oi.adjusted) &&
            (!s3250.od.adjusted || s3250.od.confirmed?.ok==true) &&
            (!s3250.oi.adjusted || s3250.oi.confirmed?.ok==true)
        btnOd3250.isEnabled=!running3250
        btnOi3250.isEnabled=!running3250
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
        updateStatus3250("Calculando cobertura con binario #11…")
        val checked=e.box
        val frozen=e.copy(box=checked)
        Thread {
            val fit=runCatching { ManualBoxSession3250.fit(s3250,frozen) }
                .getOrElse { ManualBoxSession3250.Fit3250(false,"Error: "+it.message) }
            runOnUiThread {
                running3250=false
                if(e.box==checked) e.confirmed=fit
                screen3250.invalidate()
                updateStatus3250(if(fit.ok) "Pose compatible. Podés aplicar."
                    else "Ajuste rechazado: "+fit.reason)
            }
        }.start()
    }

    private fun apply3250() {
        if(running3250)return
        if((s3250.od.adjusted&&s3250.od.confirmed?.ok!=true) ||
            (s3250.oi.adjusted&&s3250.oi.confirmed?.ok!=true)) {
            updateStatus3250("Validar cada ojo corregido antes de aplicar")
            return
        }
        running3250=true
        updateStatus3250("Recalculando medidas oficiales…")
        Thread {
            val result=runCatching {
                val corrected=ManualBoxSession3250.recompute(s3250,initial3250)
                    ?: error("No se pudo recalcular la geometría")
                val picture=exportComposite3250(corrected)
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

    /**
     * Resultado FINAL en COLOR, sin metricas ni texto incrustado.
     * Un solo recorte RGB original conserva el verdadero puente y X/Y.
     * La foto y TODAS las superposiciones comparten un único giro global
     * basado en el eje de las pupilas. No cambia valores calculados.
     */
    private fun exportComposite3250(result:MeasurementResult):String?=try {
        val photo3250=colorFace3250
            ?: error("La captura anterior no tiene RGB; repetí la foto para exportar en color")
        val w3250=photo3250.width.toFloat()
        val h3250=photo3250.height.toFloat()
        val dxPupil3250=s3250.oi.pupil.x-s3250.od.pupil.x
        val dyPupil3250=s3250.oi.pupil.y-s3250.od.pupil.y
        val rotation3250=if(abs(dxPupil3250)>10f)
            Math.toDegrees(atan((dyPupil3250/dxPupil3250).toDouble())).toFloat()
        else 0f
        val angle3250=Math.toRadians(rotation3250.toDouble())
        val cosA3250=cos(angle3250).toFloat()
        val sinA3250=sin(angle3250).toFloat()
        fun rotated3250(x:Float,y:Float)=PointF(
            cosA3250*x+sinA3250*y,
            -sinA3250*x+cosA3250*y
        )
        val corners3250=listOf(
            rotated3250(0f,0f),rotated3250(w3250,0f),
            rotated3250(0f,h3250),rotated3250(w3250,h3250)
        )
        val left3250=corners3250.minOf{it.x}
        val right3250=corners3250.maxOf{it.x}
        val top3250=corners3250.minOf{it.y}
        val bottom3250=corners3250.maxOf{it.y}
        val padding3250=8f
        val outW3250=ceil((right3250-left3250+2f*padding3250).toDouble()).toInt()
        val outH3250=ceil((bottom3250-top3250+2f*padding3250).toDouble()).toInt()
        val out3250=Bitmap.createBitmap(outW3250,outH3250,Bitmap.Config.ARGB_8888)
        try {
            val canvas3250=Canvas(out3250)
            canvas3250.drawColor(Color.WHITE)
            canvas3250.save()
            canvas3250.translate(padding3250-left3250,padding3250-top3250)
            canvas3250.rotate(-rotation3250)
            canvas3250.drawBitmap(photo3250,0f,0f,null)

            val oldPaint3250=Paint(3).apply {
                color=Color.YELLOW
                style=Paint.Style.STROKE
                strokeWidth=1.5f
                alpha=150
            }
            val filPaint3250=Paint(3).apply {
                color=Color.GREEN
                style=Paint.Style.STROKE
                strokeWidth=2.5f
            }
            val boxPaint3250=Paint(3).apply {
                color=Color.CYAN
                style=Paint.Style.STROKE
                strokeWidth=1.5f
                alpha=185
            }
            val pupilPaint3250=Paint(3).apply {
                color=Color.CYAN
                style=Paint.Style.FILL
            }
            fun eye3250(e:ManualBoxSession3250.Eye3250) {
                canvas3250.save()
                canvas3250.translate(
                    (e.ox-s3250.photoLeft).toFloat(),
                    (e.oy-s3250.photoTop).toFloat()
                )
                val old3250=e.officialFilGlobal.map{
                    PointF(it.x-e.ox,it.y-e.oy)
                }
                if(e.adjusted)drawPath3250(canvas3250,old3250,oldPaint3250)
                val placed3250=if(e.adjusted)e.confirmed!!.contour else old3250
                drawPath3250(canvas3250,placed3250,filPaint3250)
                val b3250=e.box
                canvas3250.drawRect(b3250.l,b3250.t,b3250.r,b3250.b,boxPaint3250)
                canvas3250.drawCircle(
                    e.pupil.x-e.ox,e.pupil.y-e.oy,3.8f,pupilPaint3250
                )
                canvas3250.restore()
            }
            eye3250(s3250.od)
            eye3250(s3250.oi)
            canvas3250.restore()
            android.util.Log.d(
                "MANUAL_BOX3250",
                "MANUAL_RENDER_COLOR3250 frame=GLOBAL_PUPIL_AXIS" +
                    " rotationDeg="+rotation3250+
                    " odRoiTop="+s3250.od.oy+" oiRoiTop="+s3250.oi.oy+
                    " pupilDyRawPx="+dyPupil3250+
                    " photoJpegBytes="+s3250.photoJpeg.size+
                    " metricValuesChangedByRender=false"
            )
            val file3250=File.createTempFile("dnp_manual_color_",".png",cacheDir)
            file3250.outputStream().use{
                require(out3250.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            Uri.fromFile(file3250).toString()
        } finally {
            out3250.recycle()
        }
    }catch(t:Throwable){
        android.util.Log.e("MANUAL_BOX3250","Could not export corrected COLOR result",t)
        null
    }

    /** Cada ojo se presenta como recorte RGB de la misma fotografía global. */
    private fun colorEyeBitmap3250(e:ManualBoxSession3250.Eye3250):Bitmap {
        val photo3250=colorFace3250
        val x3250=e.ox-s3250.photoLeft
        val y3250=e.oy-s3250.photoTop
        return if(photo3250!=null&&x3250>=0&&y3250>=0 &&
            x3250+e.w<=photo3250.width && y3250+e.h<=photo3250.height)
            Bitmap.createBitmap(photo3250,x3250,y3250,e.w,e.h)
        else grayBitmap3250(e) // compatibilidad sólo con sesiones antiguas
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

        override fun onDraw(c:Canvas){
            super.onDraw(c)
            val e=eye3250()
            if(bmpEye!=e.side){
                bmp?.recycle()
                bmp=colorEyeBitmap3250(e)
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
            e.confirmed?.takeIf{it.ok}?.let{drawPath3250(c,it.contour,lineEdited)}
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
            if(next!=b){
                e.box=next
                e.adjusted=next!=e.autoBox
                e.confirmed=null
                invalidate()
                updateStatus3250()
            }
            return true
        }
    }
}
