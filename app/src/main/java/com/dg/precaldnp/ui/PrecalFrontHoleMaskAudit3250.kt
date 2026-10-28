package com.dg.precaldnp.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.util.Log
import com.dg.precaldnp.vision.PrecalRigidRadialAudit3250

/**
 * Three distinct states for the Precal front: observed material, known FIL
 * holes, and unknown background. The RGB projected version is read-only.
 *
 * NO closed outer contour is fabricated. Existing FIT evidence is the only
 * observed material; close a very small raster gap in its own mask for display.
 * Holes are geometrically filled from the Z-compensated FIL and win over all
 * material. Do not feed these pixels into V9/V10, radial poses or measurements.
 */
object PrecalFrontHoleMaskAudit3250 {
    private const val TAG="PRECAL_FRONT_HOLES3250"
    private const val UNKNOWN=0
    private const val OBSERVED=1
    private const val HOLE=2

    /**
     * Read-only scale identification. Compare the SAME FIL hole perimeter samples
     * against the SAME observed RGB edge map for every scale hypothesis.
     * Scores are proximity measurements, not valid registrations.
     */
    fun auditFaceScale3250(
        captureId:String,od:List<PointF>,oi:List<PointF>,
        observedRgb:ByteArray,veto:ByteArray?,w:Int,h:Int,
        pivot:PointF,project:(Float,Float)->PointF,
        referencePxmm:Float
    ) {
        if(w<8||h<8||observedRgb.size!=w*h||
            (veto!=null&&veto.size!=w*h)||od.size<16||oi.size<16)return
        val polygons=listOf(od,oi)
        // Project once: no per-candidate correspondence selection and no FIL edits.
        val samples=polygons.map { poly ->
            poly.indices.step(4).map { idx ->
                val p=poly[idx];project(p.x,p.y)
            }
        }
        val regions=listOf("OD","OI")
        val eyeCenterY=samples.map { pts->pts.map { it.y }.average().toFloat() }
        data class Result(val s:Float,val hits:IntArray,val used:IntArray,
            val errors:FloatArray)
        val results=ArrayList<Result>()
        for(step in 0..20) {
            val scale=0.90f+step*0.01f
            val hits=IntArray(4);val used=IntArray(4)
            val errors=FloatArray(4)
            for(eye in 0..1)for(base in samples[eye]){
                val x=(pivot.x+(base.x-pivot.x)*scale).toInt()
                val y=(pivot.y+(base.y-pivot.y)*scale).toInt()
                if(x<6||y<6||x>=w-6||y>=h-6)continue
                val sector=eye*2+(if(base.y<eyeCenterY[eye])0 else 1)
                used[sector]++
                var nearest=7f
                for(dy in -5..5)for(dx in -5..5){
                    val xx=x+dx;val yy=y+dy;val k=yy*w+xx
                    if(observedRgb[k].toInt()==0 ||
                        (veto!=null&&veto[k].toInt()!=0))continue
                    val d=kotlin.math.sqrt((dx*dx+dy*dy).toFloat())
                    if(d<nearest)nearest=d
                }
                if(nearest<=2f)hits[sector]++
                errors[sector]+=nearest
            }
            results+=Result(scale,hits,used,errors)
        }
        val best=results.maxWithOrNull(compareBy<Result>(
            { r->(0..3).minOf { i->if(r.used[i]>0)r.hits[i].toFloat()/r.used[i] else 0f }},
            { r->(0..3).sumOf { i->if(r.used[i]>0)r.hits[i].toDouble()/r.used[i] else 0.0 }},
            { r->-kotlin.math.abs(r.s-1f).toDouble() }
        ))?:return
        fun summary(r:Result):String=(0..3).joinToString(" ") { i->
            val name=regions[i/2]+if(i%2==0)"_TOP" else "_BOTTOM"
            val cov=if(r.used[i]>0)r.hits[i].toFloat()/r.used[i] else 0f
            val err=if(r.used[i]>0)r.errors[i]/r.used[i] else Float.NaN
            "$name=${"%.3f".format(java.util.Locale.US,cov)}/${"%.2f".format(java.util.Locale.US,err)}px"
        }
        for(r in results)Log.i("PRECAL_FACE_SCALE_SWEEP3250",
            "capture=$captureId factor=${r.s} facePxmm=${referencePxmm*r.s} "+
            "scoreCoverageError=${summary(r)} fixedPose=true matchedOnSameRgb=true "+
            "notApplied=true")
        val base=results.first{ kotlin.math.abs(it.s-1f)<0.0001f }
        Log.i("PRECAL_FACE_SCALE_RESULT3250",
            "capture=$captureId baseline=${summary(base)} "+
            "bestFactor=${best.s} best=${summary(best)} "+
            "validPose=false diagnosticOnly=true zUnchanged=true omaUnchanged=true")
    }

    fun run(ctx:Context,captureId:String,source:Bitmap,observed:IntArray,
        od:List<PointF>,oi:List<PointF>,targetWidth:Int,targetHeight:Int,
        project:(Float,Float)->PointF) {
        if((ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)==0)return
        val sw=source.width;val sh=source.height
        if(observed.size!=sw*sh||od.size<16||oi.size<16||
            targetWidth<1||targetHeight<1) {
            Log.e(TAG,"capture=$captureId status=INVALID_SOURCE")
            return
        }
        val holes=Bitmap.createBitmap(sw,sh,Bitmap.Config.ARGB_8888)
        try {
            val cv=Canvas(holes)
            cv.drawColor(Color.BLACK)
            val p=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.WHITE;style=Paint.Style.FILL
            }
            fun path(points:List<PointF>):Path {
                val shape=Path()
                points.forEachIndexed { i,v ->
                    if(i==0)shape.moveTo(v.x,v.y) else shape.lineTo(v.x,v.y)
                }
                shape.close()
                return shape
            }
            cv.drawPath(path(od),p)
            cv.drawPath(path(oi),p)
            val pixelHoles=IntArray(sw*sh)
            holes.getPixels(pixelHoles,0,sw,0,0,sw,sh)
            val states=ByteArray(sw*sh)
            var nHole=0;var nObserved=0
            for(i in states.indices) {
                val hole=Color.red(pixelHoles[i])>127
                states[i]=when {
                    hole->{nHole++;HOLE.toByte()}
                    (observed[i] and 255)>127->{nObserved++;OBSERVED.toByte()}
                    else->UNKNOWN.toByte()
                }
            }
            fun render(w:Int,h:Int,mapping:(Int,Int)->PointF,
                name:String) {
                val pixels=IntArray(w*h) { Color.BLACK }
                // Raster may have collisions; unknown cannot erase hole/material.
                for(y in 0 until sh)for(x in 0 until sw) {
                    val st=states[y*sw+x].toInt()
                    if(st==UNKNOWN)continue
                    val q=mapping(x,y);val xx=q.x.toInt();val yy=q.y.toInt()
                    if(xx !in 0 until w||yy !in 0 until h)continue
                    val at=yy*w+xx
                    if(st==HOLE) pixels[at]=Color.rgb(12,45,50)
                    else if(pixels[at]!=Color.rgb(12,45,50))
                        pixels[at]=Color.rgb(206,58,153)
                }
                val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                try {
                    out.setPixels(pixels,0,w,0,0,w,h)
                    PrecalRigidRadialAudit3250.savePng(ctx,out,
                        "${name}_${System.currentTimeMillis()}.png")
                }finally{out.recycle()}
            }
            render(sw,sh,{x,y->PointF(x.toFloat(),y.toFloat())},
                "PRECAL_FRONT_HOLES_SOURCE")
            render(targetWidth,targetHeight,{x,y->project(x.toFloat(),y.toFloat())},
                "FACE_PRECAL_FRONT_HOLES_NEUTRAL")
            Log.i(TAG,"capture=$captureId observed=$nObserved hole=$nHole " +
                "unknown=${sw*sh-nObserved-nHole} source=FIT_BINARY+Z_FIL " +
                "bridgeSynthetic=false finalPoseApplied=false appliedToMetrics=false")
        }finally{holes.recycle()}
    }
}
