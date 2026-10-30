package com.dg.precaldnp.ui
import android.graphics.PointF
import android.graphics.Rect
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import com.dg.precaldnp.model.MeasurementResult
import kotlin.math.*
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class WorkMaskMetricFrame3250Test {
@Test fun correctedPoseManualRoundTripAndMetricsStayConsistent() {
 fun near(a:Double,b:Double,t:Double=.002){check(abs(a-b)<t){"$a != $b"}}
 val factor=18.46475/17.978674
 near(factor,1.027036254,1e-8)
 for(mirror in listOf(false,true)) {
  val pose=WorkMaskPrecalGeometry3250.Pose3250(0f,0f,500f,300f,.45f,.4f,7f,mirror)
  val final=pose.copy(sx=(pose.sx*factor).toFloat(),sy=(pose.sy*factor).toFloat())
  val frame=WorkMaskMetricFrame3250.fromPose3250(final,100,200,10f)
  fun image(x:Float,y:Float):PointF {val p=final.map(PointF(x*10,y*10));return PointF(p.x+100,p.y+200)}
  val anchor=final.map(PointF(0f,0f));near(anchor.x.toDouble(),500.0);near(anchor.y.toDouble(),300.0)
  near(frame.pxPerMmX3250,4.5*factor);near(frame.pxPerMmY3250,4.0*factor)
  fun square(l:Float,r:Float)=List(16){k->val t=k%4/4f;when(k/4){
   0->image(l+(r-l)*t,-10f);1->image(r,-10+40*t);2->image(r-(r-l)*t,30f);else->image(l,30-40*t)}}
  val od=square(-60f,-10f);val oi=square(10f,60f);val pd=image(-32f,5f);val pi=image(32f,5f)
  val a=image(0f,-100f);val b=image(0f,100f);val contacts=listOf(image(-10f,0f),image(10f,0f))
  val m=frame.metrics3250(od,oi,pd,pi,true,true,a,b,"test",contacts,"EXPERIMENTAL_BRIDGE_SCALE","test")
  near(m.dnpOdMm,32.0);near(m.dnpOiMm,32.0);near(m.heightOdMm,25.0);near(m.bridgeMm,20.0)
  fun eye(side:String,poly:List<PointF>,pupil:PointF)=checkNotNull(ManualBoxSession3250.prepareEye3250(side,
      Rect(0,0,1200,1000),ByteArray(1200000),ByteArray(1200000),poly,pupil,frame.pxPerMmX3250.toFloat(),1200,1000))
  val odEye=eye("OD",od,pd);val oiEye=eye("OI",oi,pi)
  val session=ManualBoxSession3250.Session3250(1200,1000,50f,a,b,true,true,"test",odEye,oiEye,
      metricFrame3250=frame,bridgeContactsGlobal3250=contacts)
  val cache=RuntimeEnvironment.getApplication<android.app.Application>().cacheDir
  val path=checkNotNull(ManualBoxSession3250.save(RuntimeEnvironment.getApplication<android.app.Application>(),session))
  val restored=checkNotNull(ManualBoxSession3250.load(path))
  check(restored.metricFrame3250==frame&&restored.bridgeContactsGlobal3250.size==2)
  restored.od.adjusted=true;restored.od.confirmed=ManualBoxSession3250.fit(restored,restored.od)
  val initial=MeasurementResult("","",50.0,40.0,60.0,m.diamUtilOdMm,m.diamUtilOiMm,
      m.dnpOdMm,m.dnpOiMm,m.heightOdMm,m.heightOiMm,m.bridgeMm,
      pxPerMmFace3250=m.pxPerMmFaceD,pxPerMmOd3250=m.pxPerMmOd3250,pxPerMmOi3250=m.pxPerMmOi3250,
      metricZFactor3250=1.19)
  val manual=checkNotNull(ManualBoxSession3250.recompute(restored,initial))
  near(manual.dnpOdMm,m.dnpOdMm);near(manual.altOdMm,m.heightOdMm);near(manual.puenteRawMm3250,m.bridgeMm)
  near(manual.metricZFactor3250,1.0)
  restored.od.box=restored.od.autoBox.copy(b=restored.od.autoBox.b+4f)
  restored.od.confirmed=ManualBoxSession3250.fit(restored,restored.od)
  val edited=checkNotNull(ManualBoxSession3250.recompute(restored,initial))
  check(edited.altOdMm>m.heightOdMm)
  val common=checkNotNull(ManualBoxSession3250.composition3250(restored))
  near(edited.pxPerMmOd3250,common.frame3250.pxPerMmX3250)
  near(edited.pxPerMmOd3250,edited.pxPerMmOi3250)
  for((original,finalPoint)in od.zip(common.od3250)) {
   val source=frame.toMm3250(original);val finalSource=common.frame3250.toMm3250(finalPoint)
   near(source.x.toDouble(),finalSource.x.toDouble());near(source.y.toDouble(),finalSource.y.toDouble())
  }
  val ia=frame.globalToMm3250;val ib=common.frame3250.globalToMm3250
  check((ia[0]*ia[4]-ia[1]*ia[3])*(ib[0]*ib[4]-ib[1]*ib[3])>0)
  near(ia[1]/ia[0],ib[1]/ib[0],.00001)
  near(ia[3]/ia[4],ib[3]/ib[4],.00001)
  val legacyPath=checkNotNull(ManualBoxSession3250.save(RuntimeEnvironment.getApplication<android.app.Application>(),session.copy(metricFrame3250=null,bridgeContactsGlobal3250=emptyList())))
  check(ManualBoxSession3250.load(legacyPath)?.metricFrame3250==null)
  java.io.File(legacyPath).delete()
  java.io.File(path).delete()
  println("PASS mirror=$mirror affine axes, mm roundtrip, schema3, common manual calibration, source-mm invariance, fixed roll, no extra Z")
 }
}

}
