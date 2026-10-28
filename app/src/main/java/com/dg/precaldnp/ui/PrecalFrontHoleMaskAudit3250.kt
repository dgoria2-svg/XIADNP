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
