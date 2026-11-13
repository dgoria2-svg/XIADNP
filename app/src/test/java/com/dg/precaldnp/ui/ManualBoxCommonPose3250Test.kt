package com.dg.precaldnp.ui
import android.graphics.PointF
import android.graphics.Rect
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import com.dg.precaldnp.model.MeasurementResult
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class ManualBoxCommonPose3250Test {
 @Test fun editorCropsEachEyeAndPreservesGlobalCoordinates()=checkCase3250("crop")
 @Test fun applyConfirmsCurrentBoxesAndRecalculates()=checkCase3250("apply")
 @Test fun commonScaleUpdatesDnpAndCalculatedDepth()=checkCase3250("scale")
 @Test fun reopeningPreservesEditedGeometry()=checkCase3250("reopen")
 @Test fun restoreAllEyesCanBeApplied()=checkCase3250("restore")
 @Test fun missingEyeDoesNotGenerateMetrics()=checkCase3250("mono")
 @Test fun diagramUsesPhysicalFilAndActualPupilBottom()=checkCase3250("diagram")
 @Test fun bridgeRatioCannotOverrideBetterRgbCorrespondence()=checkCase3250("bridge")
 private fun checkCase3250(case:String) {
 fun poly(l:Float)=List(16){k->val t=(k%4)/4f;when(k/4){
  0->PointF(l+180*t,70f);1->PointF(l+180,70+160*t)
  2->PointF(l+180-180*t,230f);else->PointF(l,230-160*t)}}
 val roi=Rect(20,30,580,300)
 val gray=ByteArray(roi.width()*roi.height()){(it%251).toByte()}
 fun eye(side:String,l:Float)=checkNotNull(ManualBoxSession3250.prepareEye3250(
  side,roi,gray,gray,poly(l),PointF(l+90,140f),4f,600,350))
 val odBase=eye("OD",60f);val oiBase=eye("OI",360f)
 // The diagram requires an independently persisted FLAT Precal FIL.
 // Do not make the production renderer fall back to the pose-adjusted polygon.
 val od=if(case=="diagram")odBase.copy(visibleFlatFilGlobal3250=poly(60f))else odBase
 val oi=if(case=="diagram")oiBase.copy(visibleFlatFilGlobal3250=poly(360f))else oiBase
 val s=ManualBoxSession3250.Session3250(600,350,45f,PointF(300f,0f),PointF(300f,350f),
  true,true,"native",od,oi,metricFrame3250=WorkMaskMetricFrame3250(listOf(.25,0.0,0.0,0.0,.25,0.0)),bridgeScaleFactor3250=1.027f)
 val initial=MeasurementResult("","",45.0,40.0,60.0,60.0,60.0,37.5,37.5,22.5,22.5,18.0,vertexCalculatedOdMm3250=14.0,vertexCalculatedOiMm3250=15.0)
 when(case) {
  "crop"->{
   check(od.ox+od.w<oi.pupil.x&&oi.ox>od.pupil.x){"Editor still shows both eyes"}
   val x=od.autoBox.l.toInt();val y=od.autoBox.t.toInt()
   check(od.gray[y*od.w+x]==gray[(od.oy+y-roi.top)*roi.width()+od.ox+x-roi.left])
   check(od.global(PointF(od.autoBox.l,od.autoBox.t))==poly(60f).first())
  }
  "bridge"->{
   val pose=WorkMaskPrecalGeometry3250.Pose3250(0f,0f,0f,0f,1f,1f,0f,false)
   val edge=ByteArray(300*300);val dist=FloatArray(edge.size){100f}
   val samples=List(64){k->PointF(60f+(k%8)*20,60f+(k/8)*20)}
       .mapIndexed{k,p->WorkMaskPrecalGeometry3250.Sample3250(p,k%16)}
   for(sample in samples){val i=sample.p.y.toInt()*300+sample.p.x.toInt();edge[i]=1;dist[i]=0f}
   val evidence=WorkMaskRgbEvidence3250.Evidence3250(Rect(0,0,300,300),ByteArray(90000){1},edge,dist,FloatArray(90000),1f,64)
   val initial=WorkMaskPrecalGeometry3250.Fit3250(pose,1f,1f,List(16){1f},listOf(8,8),0f,true,"RGB_MATCH",false,1,1f,1f,64,64,1f,BooleanArray(64){true},pose)
   val candidate=WorkMaskPrecalGeometry3250.recheck3250(evidence,samples,initial,pose.copy(sx=.9716021f,sy=.9716021f),1f)
   check(candidate.coverage<initial.coverage)
   check(!WorkMaskPrecalGeometry3250.bridgeCorrectionSupported3250(initial,candidate)){"Bridge equality can still override a better RGB pose"}
   check(WorkMaskPrecalGeometry3250.bridgeCorrectionSupported3250(initial,initial))
  }
  "apply"->{
   od.box=od.autoBox.copy(b=od.autoBox.b+8);od.adjusted=true
   val changed=checkNotNull(ManualBoxSession3250.recompute(s,initial)){"Apply silently requires a separate confirmation"}
   check(changed.altOdMm>initial.altOdMm)
   check(changed.pxPerMmFace3250.isFinite())
   check(kotlin.math.abs(changed.pxPerMmFace3250-4.0)<.001)
   check(od.confirmed?.ok==true)
  }
  "scale"->{
   for(e in listOf(od,oi)) {
    val b=e.autoBox
    fun x(v:Float)=300+(v+e.ox-300)*1.05f-e.ox
    fun y(v:Float)=150+(v+e.oy-150)*1.03f-e.oy
    e.box=ManualBoxSession3250.Box3250(x(b.l),y(b.t),x(b.r),y(b.b));e.adjusted=true
    e.confirmed=ManualBoxSession3250.fit(s,e)
   }
   val m=checkNotNull(ManualBoxSession3250.recompute(s,initial))
   check(kotlin.math.abs(m.pxPerMmFace3250-4.2)<.001){"Manual pose scale stays frozen: ${m.pxPerMmFace3250}"}
   check(kotlin.math.abs(m.dnpOdMm-37.5/1.05)<.002)
   check(kotlin.math.abs(m.dnpOiMm-37.5/1.05)<.002)
   check(kotlin.math.abs(m.vertexCalculatedOdMm3250-14/1.05)<.002)
   check(kotlin.math.abs(m.vertexCalculatedOiMm3250-15/1.05)<.002)
   check(m.vertexDistanceMm3250.isNaN())
  }
  "mono"->{
   od.box=od.autoBox.copy(r=od.autoBox.r+8);od.adjusted=true
   val mono=s.copy(oiReal=false)
   val m=checkNotNull(ManualBoxSession3250.recompute(mono,initial))
   check(m.dnpOdMm.isFinite()&&m.dnpOiMm.isNaN()&&m.pxPerMmOi3250.isNaN())
   check(m.vertexDistanceMm3250.isNaN())
  }
  "restore"->{
   od.box=od.autoBox.copy(b=od.autoBox.b+8);od.adjusted=true
   checkNotNull(ManualBoxSession3250.recompute(s,initial))
   od.box=od.autoBox;od.adjusted=false;od.confirmed=null
   val restored=checkNotNull(ManualBoxSession3250.recompute(s,initial))
   check(kotlin.math.abs(restored.dnpOdMm-37.5)<.001&&kotlin.math.abs(restored.altOdMm-22.5)<.001)
  }
  "diagram"->{
   od.box=od.autoBox.copy(b=od.autoBox.b+8);od.adjusted=true
   val m=checkNotNull(ManualBoxSession3250.recompute(s,initial))
   val d=checkNotNull(WorkMaskMetricDiagram3250.build3250(s,m))
   val eye=d.eyes3250.first()
   check(kotlin.math.abs(eye.bottom3250!!.y-eye.pupil3250!!.y-m.altOdMm)<.001)
   check(kotlin.math.abs(kotlin.math.abs(eye.pupil3250!!.x-eye.mid3250!!.x)-m.dnpOdMm)<.001)
   val xs=eye.fil3250.map{it.x};check(kotlin.math.abs(xs.max()-xs.min()-45)<.001)
  }
  "reopen"->{
   od.box=od.autoBox.copy(b=od.autoBox.b+8);od.adjusted=true
   od.confirmed=ManualBoxSession3250.fit(s,od)
   val path=checkNotNull(ManualBoxSession3250.save(RuntimeEnvironment.getApplication(),s))
   val restored=checkNotNull(ManualBoxSession3250.load(path))
   check(restored.od.box==od.box&&restored.od.adjusted){"Reopening discards the edited BOX"}
   check(restored.od.confirmed?.ok==true)
   check(restored.bridgeScaleFactor3250==1.027f)
   check(checkNotNull(ManualBoxSession3250.recompute(restored,initial)).altOdMm>initial.altOdMm)
   java.io.File(path).delete()
  }
 }
 println("PASS manual ${case}")
}

}
