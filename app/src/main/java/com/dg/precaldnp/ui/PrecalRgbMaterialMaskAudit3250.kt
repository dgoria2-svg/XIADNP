package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import com.dg.precaldnp.vision.DnpRgbHvScoreIdentifier3250
import kotlin.math.cos
import kotlin.math.sin
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Diagnostico RGB de MATERIAL solamente; no estima FIL, pose, escala o rampa.
 * Reutiliza eye hard / brow raw del pipeline actual. NO inventa contornos cerrados.
 * Inspirado en el residual Lab local de frame_mask(2)(3).py.
 */
object PrecalRgbMaterialMaskAudit3250 {
    fun save3250(ctx: Context, photo: Bitmap,
        frame: PrecalGuidedEvidence3250.Frame3250,
        eyes: List<PrecalRgbRadialFusionDebug3250.Eye3250>,
        scores: List<DnpRgbHvScoreIdentifier3250.Pack3250>) {
        val w=frame.width3250;val h=frame.height3250
        val left=frame.roiLeft3250;val top=frame.roiTop3250
        if(w<32||h<32||left<0||top<0||left+w>photo.width||top+h>photo.height)return
        val roi=Bitmap.createBitmap(photo,left,top,w,h)
        val input=Mat();val rgbMat=Mat();val lab=Mat();val background=Mat()
        try {
            Utils.bitmapToMat(roi,input)
            Imgproc.cvtColor(input,rgbMat,Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgbMat,lab,Imgproc.COLOR_RGB2Lab)
            val irisSpan=eyes.filter{it.pupilReal3250}.let{
                if(it.size>=2)abs(it[0].pupilGlobal3250.x-it[1].pupilGlobal3250.x)else w*.35f
            }
            val k=((irisSpan*.16f).roundToInt().coerceIn(5,25) or 1)
            Imgproc.medianBlur(lab,background,k)
            val raw=ByteArray(w*h*3)
            val bg=ByteArray(w*h*3)
            lab.get(0,0,raw);background.get(0,0,bg)
            val eyeHard=ByteArray(w*h);val brow=ByteArray(w*h)
            val hs=ByteArray(w*h);val vs=ByteArray(w*h);val orientations=FloatArray(w*h)
            val hasHv=BooleanArray(w*h)
            val within=BooleanArray(w*h)
            for((ei,e) in eyes.withIndex()){
                val score=scores.getOrNull(ei)
                val er=e.roiGlobal3250
                val ew=er.width();val eh=er.height()
                if(ew<=0||eh<=0)continue
                for(y in 0 until eh)for(x in 0 until ew){
                    val xx=er.left+x-left;val yy=er.top+y-top
                    if(xx !in 0 until w||yy !in 0 until h)continue
                    val dst=yy*w+xx;val src=y*ew+x
                    within[dst]=true
                    if(e.eyeVetoU83250?.getOrNull(src)?.toInt()!=0)eyeHard[dst]=1
                    if(e.browVetoU83250?.getOrNull(src)?.toInt()!=0)brow[dst]=1
                    if(score!=null && score.width3250==ew && score.height3250==eh){
                        hs[dst]=score.hScoreU83250[src];vs[dst]=score.vScoreU83250[src]
                        orientations[dst]=score.orientationDeg3250[src];hasHv[dst]=true
                    }
                }
            }
            val residual=FloatArray(w*h)
            val valid=ArrayList<Float>(w*h/2)
            for(i in residual.indices){
                if(!within[i])continue
                val off=i*3
                val dl=(raw[off].toInt() and 255)-(bg[off].toInt() and 255)
                val da=(raw[off+1].toInt() and 255)-(bg[off+1].toInt() and 255)
                val db=(raw[off+2].toInt() and 255)-(bg[off+2].toInt() and 255)
                val v=hypot(dl.toDouble(),hypot(da*1.5,db*1.5)).toFloat()
                residual[i]=v
                if(eyeHard[i].toInt()==0&&brow[i].toInt()==0)valid.add(v)
            }
            if(valid.size<100)return
            valid.sort()
            val med=valid[valid.size/2]
            val q80=valid[(valid.size*8/10).coerceAtMost(valid.lastIndex)]
            val threshold=max(12f,max(med*2.2f,q80*1.10f))
            // Transicion de Lab a ambos lados de la NORMAL de RGB Di Zenzo.
            // No depende del FIL ni de una pose; no normaliza colores de todo el ROI.
            val directional=FloatArray(w*h)
            val colorDelta=FloatArray(w*h)
            val fused=FloatArray(w*h)
            val candidate=ByteArray(w*h)
            fun deltaLab(a:Int,b:Int):Float{
                val aa=a*3;val bb=b*3
                val dl=((raw[aa].toInt() and 255)-(raw[bb].toInt() and 255)).toDouble()
                val da=((raw[aa+1].toInt() and 255)-(raw[bb+1].toInt() and 255))*1.5
                val db=((raw[aa+2].toInt() and 255)-(raw[bb+2].toInt() and 255))*1.5
                return hypot(dl,hypot(da,db)).toFloat()
            }
            var hvAvailable=0
            for(y in 4 until h-4)for(x in 4 until w-4){
                val i=y*w+x
                if(!within[i]||eyeHard[i].toInt()!=0||!hasHv[i])continue
                hvAvailable++
                val rad=Math.toRadians(orientations[i].toDouble())
                val nx=cos(rad).toFloat();val ny=sin(rad).toFloat()
                // H representa borde de trazo horizontal (normal Y);
                // V borde de trazo vertical (normal X).
                val hval=(hs[i].toInt() and 255)/255f
                val vval=(vs[i].toInt() and 255)/255f
                val dir=(kotlin.math.abs(ny)*hval+kotlin.math.abs(nx)*vval).coerceIn(0f,1f)
                directional[i]=dir
                // Dos muestras próximas a cada lado, sin incluir el pixel central.
                var dsum=0f;var count=0
                for(distance in 2..4){
                    val x1=(x+nx*distance).roundToInt();val y1=(y+ny*distance).roundToInt()
                    val x2=(x-nx*distance).roundToInt();val y2=(y-ny*distance).roundToInt()
                    val a=y1*w+x1;val b=y2*w+x2
                    if(within[a]&&within[b]&&eyeHard[a].toInt()==0&&eyeHard[b].toInt()==0){
                        dsum+=deltaLab(a,b);count++
                    }
                }
                if(count==0)continue
                val delta=dsum/count
                colorDelta[i]=delta
                val lab=(residual[i]/(threshold*2f)).coerceIn(0f,1f)
                val transition=(delta/(threshold*2f)).coerceIn(0f,1f)
                // Conservar señal LAB con dos apoyos independientes.
                val score=(lab*.25f+dir*.35f+transition*.40f)*
                    if(brow[i].toInt()!=0)0.50f else 1f
                fused[i]=score
                if(lab>=.35f && dir>=.12f && transition>=.12f && score>=.36f)
                    candidate[i]=if(brow[i].toInt()!=0)2 else 1
            }
            // Continuidad local, sin búsquedas de pose ni cierre artificial.
            // Evaluar componentes por extensión geográfica, geometría lineal
            // local y contacto con ceja. La ceja sigue siendo SOFT/ambigua.
            val seen=BooleanArray(w*h);val coherent=ByteArray(w*h)
            val stack=IntArray(w*h)
            var groups=0;var sizeable=0;var rejected=0
            var retainedPixels=0;var ambiguousPixels=0
            for(seed in candidate.indices){
                if(candidate[seed].toInt()==0||seen[seed])continue
                var n=1;var cursor=0;stack[0]=seed;seen[seed]=true
                var minX=w;var maxX=0;var minY=h;var maxY=0;var browCount=0
                var sumX=0.0;var sumY=0.0
                while(cursor<n){
                    val at=stack[cursor++];val x=at%w;val y=at/w
                    minX=minOf(minX,x);maxX=maxOf(maxX,x)
                    minY=minOf(minY,y);maxY=maxOf(maxY,y)
                    sumX+=x;sumY+=y
                    if(brow[at].toInt()!=0)browCount++
                    for(dy in -1..1)for(dx in -1..1){
                        val xx=x+dx;val yy=y+dy
                        if(xx !in 0 until w||yy !in 0 until h)continue
                        val pos=yy*w+xx
                        if(!seen[pos]&&candidate[pos].toInt()!=0){
                            seen[pos]=true;stack[n++]=pos
                        }
                    }
                }
                groups++
                val spanX=maxX-minX+1;val spanY=maxY-minY+1
                val span=maxOf(spanX,spanY)
                // No confundir textura aislada con una pared longitudinal.
                // Evitar umbrales dependientes de escala/pxmm: sólo diagnóstico.
                val extended=n>=12&&span>=12
                val browFraction=browCount.toFloat()/n
                if(extended) {
                    sizeable++
                    for(j in 0 until n){
                        val at=stack[j]
                        // No dar autoridad automática a un componente de ceja:
                        // aunque conecte con aro, cada píxel marcado sigue ambiguo.
                        coherent[at]=if(brow[at].toInt()!=0 || browFraction>=0.65f)2 else 1
                        if(coherent[at].toInt()==2)ambiguousPixels++ else retainedPixels++
                    }
                }else rejected++
            }
            // Agrupación conservadora: los espacios sin evidencia permanecen vacíos.
            // No se reconstruyen regiones ni se traza el FIL desde esta máscara.
            val stamp=System.currentTimeMillis()
            val sourcePixels=IntArray(w*h);roi.getPixels(sourcePixels,0,w,0,0,w,h)
            val pre=frame.neutralPrecalMaskU83250
            for(panel in 0..5){
                val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                try{
                    val pixels=IntArray(w*h)
                    for(i in pixels.indices){
                        val v=residual[i].roundToInt().coerceIn(0,255)
                        pixels[i]=when(panel){
                            0->Color.rgb(v,v,v)
                            1->when(coherent[i].toInt()){
                                1->Color.CYAN
                                2->Color.rgb(255,140,0)
                                else->if(candidate[i].toInt()!=0)Color.DKGRAY else Color.BLACK
                            }
                            2->when {
                                coherent[i].toInt()==1->Color.CYAN
                                coherent[i].toInt()==2->Color.rgb(255,140,0)
                                (pre?.getOrNull(i)?.toInt() ?: 0)!=0 ->Color.MAGENTA
                                else->sourcePixels[i]
                            }
                            3->when(coherent[i].toInt()){
                                1->Color.CYAN
                                2->Color.rgb(255,140,0)
                                else->Color.BLACK
                            }
                            4-> { val t=(directional[i]*255f).roundToInt().coerceIn(0,255)
                                Color.rgb(t,t,t) }
                            else-> { val t=(colorDelta[i]/(threshold*2f)*255f).roundToInt().coerceIn(0,255)
                                Color.rgb(t,t,t) }
                        }
                    }
                    out.setPixels(pixels,0,w,0,0,w,h)
                    val c=Canvas(out)
                    val label=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=16f}
                    c.drawText(when(panel){
                        0->"RGB LAB LOCAL MATERIAL RESIDUAL"
                        1->"RGB MATERIAL cyan / BROW AMBIGUOUS orange"
                        2->"RGB MATERIAL + NEUTRAL PRECAL MASK magenta"
                        3->"RGB CONNECTED MATERIAL / AMBIGUOUS BROW"
                        4->"RGB LAB H-V DIRECTIONAL SCORE"
                        else->"RGB LAB NORMAL COLOR TRANSITION"
                    },8f,20f,label)
                    PrecalRigidRadialAudit3250.savePng(ctx,out,
                        "${listOf("RGB_LAB_MATERIAL_RESIDUAL","RGB_MATERIAL_CANDIDATES",
                            "RGB_MATERIAL_VS_PRECAL","RGB_MATERIAL_CONNECTED",
                            "RGB_LAB_HV_DIRECTIONAL","RGB_LAB_NORMAL_COLOR_DELTA")[panel]}_${stamp}.png")
                }finally{out.recycle()}
            }
            Log.i("RGB_MATERIAL_MASK3250","kernel=$k threshold=$threshold " +
                "median=$med q80=$q80 hvAvailable=$hvAvailable components=$groups sizeable=$sizeable rejected=$rejected " +
                "retainedPixels=$retainedPixels ambiguousPixels=$ambiguousPixels " +
                "eyeHard=${eyeHard.count{it.toInt()!=0}} browSoft=${brow.count{it.toInt()!=0}} " +
                "pose=false scale=false filModified=false metricsAuthorized=false")
        }finally{
            background.release();lab.release();rgbMat.release();input.release();roi.recycle()
        }
    }
}
