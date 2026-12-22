package com.dg.precaldnp.ui

import kotlin.math.*

/** Port of Windows V6 encastre.py. Coordinates in mm; measured Z uses original sign. */
object PrecalFilOptimizerV6 {
 data class Point(val x:Double,val y:Double,val mx:Double?=null,val my:Double?=null,val mz:Double?=null,val coherent:Boolean=false)
 data class Eye(val side:String,val points:List<Point>,val prior:Double?=null)
 data class Input(val minHeight:Double,val bridgeZ:Double,val paperControlPassed:Boolean?,val eyes:List<Eye>)
 data class Side(val side:String,val status:String,val points:Int,val nasal:Int?=null,val temporal:Int?=null,val initial:Double?=null,val prior:Double?=null,val bounds:List<Double>?=null,val angle:Double?=null,val signedAngle:Double?=null,val meanMm:Double?=null,val loss:Double?=null,val boundary:Boolean?=null)
 data class Result(val heightBounds:List<Double>,val paperControlPassed:Boolean?,val sides:List<Side>,val elevation:Double?,val semisuma:Double?,val heightBoundary:Boolean?)
 private data class Candidate(val angle:Double,val mean:Double,val loss:Double,val boundary:Boolean)
 private data class Work(val side:Side,val best:List<Candidate> = emptyList())
 private fun grid(a:Double,b:Double):List<Double> = (listOf(a,b)+(ceil(a*10).toInt()..floor(b*10).toInt()).map{it/10.0}).distinct().sorted()
 private fun percentile(s:List<Double>,p:Double):Double { val i=(s.size-1)*p; val j=floor(i).toInt(); return s[j]+(s[ceil(i).toInt()]-s[j])*(i-j) }
 fun calculate(input:Input):Result {
  val lo=input.minHeight; val hi=-input.bridgeZ
  require(lo.isFinite() && hi.isFinite() && lo>=0 && lo<=hi) { "Límites físicos inválidos" }
  val hs=grid(lo,hi)
  val work=listOf("imageLeft","imageRight").mapIndexed { k,name ->
   val e=input.eyes.first{it.side==name}; val sign=if(k==0) 1 else -1
   val min=e.points.minOf{it.x}; val max=e.points.maxOf{it.x}; val pivot=if(k==0) max else min; val span=max-min
   val v=e.points.filter{it.coherent && it.mx!=null && it.my!=null && it.mz!=null}
   fun u(p:Point)=sign*(pivot-p.x)
   val nasal=v.filter{u(it)<=.25*span}; val temporal=v.filter{u(it)>=.75*span}
   if(nasal.size<3 || temporal.size<3) return@mapIndexed Work(Side(name,"evidencia insuficiente",v.size))
   val slopes=temporal.flatMap{t->nasal.map{n->atan2(-t.mz!!+n.mz!!,u(t)-u(n))*180/PI}}.sorted()
   var a=percentile(slopes,.1); var b=percentile(slopes,.9); val initial=e.prior?:percentile(slopes,.5)
   if(e.prior!=null){a=maxOf(a,initial-1);b=minOf(b,initial+1)}
   if(!(a>=0 && a<=b && b<=30)) return@mapIndexed Work(Side(name,"intervalo angular no admisible",v.size,bounds=listOf(a,b)))
   val angles=grid(a,b)
   val best=hs.map{h->angles.mapIndexed{i,angle->
    val r=angle*PI/180; var sum=0.0; var loss=0.0
    for(p in v){val x=pivot+(p.x-pivot)*cos(r);val z=-(p.x-pivot)*sin(r)*sign+h;val dx=x-p.mx!!;val dy=p.y-p.my!!;val dz=z+p.mz!!;val d=sqrt(dx*dx+dy*dy+dz*dz);sum+=d;loss+=if(d<=2) d*d/2 else 2*(d-1)}
    Candidate(angle,sum/v.size,loss/v.size,i==0||i==angles.lastIndex)
   }.minByOrNull{it.loss}!!}
   Work(Side(name,"experimental",v.size,nasal.size,temporal.size,initial,e.prior,listOf(a,b)),best)
  }
  val good=work.filter{it.best.isNotEmpty()}; val j=if(good.isEmpty()) null else hs.indices.minByOrNull{i->good.map{it.best[i].loss}.average()}
  val sides=work.mapIndexed{k,w->if(j==null||w.best.isEmpty()) w.side else {val c=w.best[j];w.side.copy(angle=c.angle,signedAngle=c.angle*(if(k==0) 1 else -1),meanMm=c.mean,loss=c.loss,boundary=c.boundary)}}
  return Result(listOf(lo,hi),input.paperControlPassed,sides,j?.let{hs[it]},if(good.size==2) sides.map{it.angle!!}.average() else null,j?.let{it==0||it==hs.lastIndex})
 }
}
