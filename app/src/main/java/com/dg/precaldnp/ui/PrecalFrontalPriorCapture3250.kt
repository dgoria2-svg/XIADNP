package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.vision.EdgeMapBuilder3250
import com.dg.precaldnp.vision.PrecalFrontMatch3250
import com.dg.precaldnp.vision.TemplateGeometryResult3250
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.math.roundToInt

/** Observed front, in the sheet's metric coordinates. No panto/wrap angles are invented here. */
object PrecalFrontalPriorCapture3250 {
    fun create3250(ctx3250: Context, sourceUri3250: Uri, geometry3250: TemplateGeometryResult3250,
        trace3250: ShapeTraceResult): PrecalFrontalPrior3250? = runCatching {
        require(trace3250.outlinePx.size>=32 && trace3250.pxPerMm.isFinite() && trace3250.pxPerMm>0)
        val source3250=ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx3250.contentResolver,sourceUri3250)) {
                decoder3250,_,_ ->
            decoder3250.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
            decoder3250.setTargetSize(geometry3250.sourceWidthPx3250,geometry3250.sourceHeightPx3250)
        }
        val work3250=try {
            require(source3250.width==geometry3250.sourceWidthPx3250 && source3250.height==geometry3250.sourceHeightPx3250)
            PrecalBinaryArchive3250.rectify3250(source3250,PrecalBurstAudit3250.geometry3250(geometry3250))
        } finally { source3250.recycle() }
        val binary3250=EdgeMapBuilder3250.buildPrecalBinaryFromGray3250(work3250.gray3250,
            work3250.width3250,work3250.height3250,work3250.invalid3250)
        val origin3250=work3250.metadata3250.getJSONArray("origin_in_measurement_rectified_px")
        val tl3250=geometry3250.markerCentersTarget[0]
        val ppmX3250=geometry3250.pxPerMmMarkersX
        val ppmY3250=geometry3250.pxPerMmMarkersY
        fun x3250(mm3250: Double)=(tl3250.x+(mm3250-30)*ppmX3250-origin3250.getDouble(0)).roundToInt()
            .coerceIn(0,work3250.width3250)
        fun y3250(mm3250: Double)=(tl3250.y+(mm3250-16.805)*ppmY3250-origin3250.getDouble(1)).roundToInt()
            .coerceIn(0,work3250.height3250)
        // Inside the printed rectangle: remove its ink, retain the photographed front and bridge.
        val l3250=x3250(20.0);val r3250=x3250(190.0);val t3250=y3250(190.0);val b3250=y3250(263.0)
        val w3250=r3250-l3250;val h3250=b3250-t3250
        require(w3250>100 && h3250>100)
        val crop3250=ByteArray(w3250*h3250)
        for(y3250 in 0 until h3250) binary3250.copyInto(crop3250,y3250*w3250,
            (t3250+y3250)*work3250.width3250+l3250,(t3250+y3250)*work3250.width3250+r3250)
        val minX3250=trace3250.outlinePx.minOf { it.x };val maxX3250=trace3250.outlinePx.maxOf { it.x }
        val minY3250=trace3250.outlinePx.minOf { it.y };val maxY3250=trace3250.outlinePx.maxOf { it.y }
        val cx3250=(minX3250+maxX3250)*0.5f;val cy3250=(minY3250+maxY3250)*0.5f
        val template3250=(0 until minOf(800,trace3250.outlinePx.size)).map { k3250 ->
            val p3250=trace3250.outlinePx[k3250*trace3250.outlinePx.size/minOf(800,trace3250.outlinePx.size)]
            Point3250(p3250.x-cx3250,p3250.y-cy3250)
        }
        val mat3250=Mat(h3250,w3250,CvType.CV_8UC1);val small3250=Mat();val inverse3250=Mat();val dt3250=Mat()
        val left3250: PrecalFrontalPrior3250.Fit3250
        val right3250: PrecalFrontalPrior3250.Fit3250
        try {
            mat3250.put(0,0,crop3250)
            val sw3250=w3250/4;val sh3250=h3250/4
            Imgproc.resize(mat3250,small3250,org.opencv.core.Size(sw3250.toDouble(),sh3250.toDouble()),0.0,0.0,Imgproc.INTER_AREA)
            // Pooling is used ONLY by registration. The stored binary is never altered.
            Imgproc.threshold(small3250,inverse3250,0.0,255.0,Imgproc.THRESH_BINARY_INV)
            Imgproc.distanceTransform(inverse3250,dt3250,Imgproc.DIST_L2,3)
            val distances3250=FloatArray(sw3250*sh3250).also { dt3250.get(0,0,it) }
            val sx3250=sw3250.toFloat()/w3250;val sy3250=sh3250.toFloat()/h3250
            val sample3250=(0 until 96).map { k3250 ->
                val p3250=template3250[k3250*template3250.size/96]
                Point3250(p3250.x3250*sx3250,p3250.y3250*sy3250)
            }
            val halfW3250=((maxX3250-minX3250)*sx3250*0.5f).roundToInt()
            val halfH3250=((maxY3250-minY3250)*sy3250*0.5f).roundToInt()
            fun fit3250(xs3250: IntRange): PrecalFrontalPrior3250.Fit3250 {
                val coarse3250=checkNotNull(PrecalFrontMatch3250.match3250(distances3250,sw3250,sh3250,
                    sample3250,xs3250,halfH3250..(sh3250-halfH3250),2)) { "front_has_insufficient_outline_evidence" }
                return coarse3250.copy(center3250=Point3250(coarse3250.center3250.x3250/sx3250,
                    coarse3250.center3250.y3250/sy3250))
            }
            left3250=fit3250(halfW3250..(sw3250/2-10))
            right3250=fit3250((sw3250/2+10)..(sw3250-halfW3250))
        } finally { listOf(mat3250,small3250,inverse3250,dt3250).forEach { it.release() } }
        val file3250=File(File(ctx3250.cacheDir,"precal_front_prior_3250").apply { mkdirs() },
            "front_${System.currentTimeMillis()}.png")
        val pixels3250=IntArray(crop3250.size) { i3250 -> if(crop3250[i3250].toInt()!=0) -1 else 0xff000000.toInt() }
        val bitmap3250=Bitmap.createBitmap(pixels3250,w3250,h3250,Bitmap.Config.ARGB_8888)
        try { file3250.outputStream().use { check(bitmap3250.compress(Bitmap.CompressFormat.PNG,100,it)) } }
        finally { bitmap3250.recycle() }
        val prior3250=PrecalFrontalPrior3250(FileProvider.getUriForFile(ctx3250,
            "${ctx3250.packageName}.fileprovider",file3250).toString(),w3250,h3250,trace3250.pxPerMm,
            template3250,left3250,right3250)
        Log.d("PRECAL_FRONT_PRIOR3250","saved=true view=INTERNAL size=${w3250}x$h3250 pxmm=${trace3250.pxPerMm} "+
            "leftSupport=${left3250.support3250} rightSupport=${right3250.support3250} file=${file3250.name}")
        prior3250
    }.getOrElse {
        Log.w("PRECAL_FRONT_PRIOR3250","saved=false reason=${it.message}",it)
        null
    }
}
