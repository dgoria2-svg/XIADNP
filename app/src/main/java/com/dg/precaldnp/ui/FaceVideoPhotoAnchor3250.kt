package com.dg.precaldnp.ui

import android.graphics.PointF
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import org.opencv.video.Video
import kotlin.math.*

/** Experimental video audit. The winning still determines the geometry; observed
 * video pixels determine evidence. No metric authority or anatomical side inference. */
object FaceVideoPhotoAnchor3250 {
    data class V(val x:Double,val y:Double)
    data class Sample(val p:V,val n:V,val source:Int,val sector:Int,val vertex:Int)
    data class Reference(val samples:List<Sample>,val veto:List<List<V>>,
        val token:String?,val mirror:Boolean,val coverage:Double,val sectors:List<Int>)
    private data class Basis(val mid:V,val span:Double,val c:Double,val s:Double) {
        fun normalize(p:V):V {
            val x=p.x-mid.x;val y=p.y-mid.y
            return V((c*x+s*y)/span,(-s*x+c*y)/span)
        }
        fun map(p:V):V=V(mid.x+span*(c*p.x-s*p.y),mid.y+span*(s*p.x+c*p.y))
        fun normal(p:V):V=V(c*p.x-s*p.y,s*p.x+c*p.y)
    }
    private fun basis(a:V,b:V):Basis? {
        val (l,r)=if(a.x<b.x)a to b else b to a
        val dx=r.x-l.x;val dy=r.y-l.y;val span=hypot(dx,dy)
        if(!span.isFinite()||span<20.0)return null
        return Basis(V((l.x+r.x)/2,(l.y+r.y)/2),span,dx/span,dy/span)
    }
    fun build(fils:List<List<PointF>>,p1:PointF,p2:PointF,eyes:List<List<PointF>>,
        brows:List<List<PointF>>,token:String?,mirror:Boolean,coverage:Double,sectors:List<Int>):Reference? {
        if(token==null||coverage<.45||sectors.size!=2||sectors.any{it<6}||fils.size!=2)return null
        val b=basis(V(p1.x.toDouble(),p1.y.toDouble()),V(p2.x.toDouble(),p2.y.toDouble()))?:return null
        fun norm(p:PointF)=b.normalize(V(p.x.toDouble(),p.y.toDouble()))
        val result=ArrayList<Sample>()
        for((eye,poly) in fils.withIndex()){
            if(poly.size<100||poly.any{!it.x.isFinite()||!it.y.isFinite()})return null
            val p=poly.map(::norm)
            val cx=(p.minOf{it.x}+p.maxOf{it.x})/2
            val cy=(p.minOf{it.y}+p.maxOf{it.y})/2
            val groups=Array(8){ArrayList<Sample>()}
            for(i in p.indices){
                val prev=p[(i+p.size-1)%p.size];val next=p[(i+1)%p.size]
                val dx=next.x-prev.x;val dy=next.y-prev.y;val n=hypot(dx,dy)
                if(n<1e-9)continue
                val sec=(((atan2(p[i].y-cy,p[i].x-cx)+PI)/(2*PI))*8).toInt().coerceIn(0,7)
                groups[sec].add(Sample(p[i],V(-dy/n,dx/n),eye,sec,i))
            }
            for(g in groups){
                if(g.size<20)return null
                for(k in 0 until 20)result.add(g[k*(g.size-1)/19])
            }
        }
        val veto=(eyes+brows).filter{it.size>=3&&it.all{p->p.x.isFinite()&&p.y.isFinite()}}.map{it.map(::norm)}
        return Reference(result,veto,token,mirror,coverage,sectors.toList())
    }

    private data class Frame(val index:Int,val basis:Basis,val delta:Long)
    private data class Hit(val sample:Sample,val xy:V,val projected:V,val distance:Double,val agreement:Double)
    private data class Candidate(val frame:Frame,val hits:List<Hit>,val score:Double)
    private fun inside(p:V,poly:List<V>):Boolean{
        var yes=false;var j=poly.lastIndex
        for(i in poly.indices){
            val a=poly[i];val b=poly[j]
            if((a.y>p.y)!=(b.y>p.y)&&p.x<(b.x-a.x)*(p.y-a.y)/(b.y-a.y)+a.x)yes=!yes
            j=i
        }
        return yes
    }
    private class Evidence(g:Mat,e:Mat){
        val w=e.cols();val h=e.rows()
        val edge=ByteArray(w*h).also{e.get(0,0,it)}
        val dx=FloatArray(w*h);val dy=FloatArray(w*h)
        init {
            val eq=Mat();val gx=Mat();val gy=Mat()
            val clahe=Imgproc.createCLAHE(2.0,Size(8.0,8.0))
            try{clahe.apply(g,eq);Imgproc.Scharr(eq,gx,CvType.CV_32F,1.0,0.0)
                Imgproc.Scharr(eq,gy,CvType.CV_32F,0.0,1.0);gx.get(0,0,dx);gy.get(0,0,dy)
            }finally{eq.release();gx.release();gy.release();clahe.collectGarbage()}
        }
        fun pick(s:Sample,f:Frame,ref:Reference,center:V,radius:Double,guide:V,maxGuide:Double):Hit?{
            val n=f.basis.normal(s.n);var best:Hit?=null;var cost=Double.POSITIVE_INFINITY
            val reach=ceil(radius).toInt()
            for(y in max(0,center.y.roundToInt()-reach)..min(h-1,center.y.roundToInt()+reach))
                for(x in max(0,center.x.roundToInt()-reach)..min(w-1,center.x.roundToInt()+reach)){
                    val i=y*w+x;if(edge[i].toInt()==0)continue
                    val p=V(x.toDouble(),y.toDouble())
                    val d=hypot(p.x-center.x,p.y-center.y)
                    if(d>radius||hypot(p.x-guide.x,p.y-guide.y)>maxGuide)continue
                    if(ref.veto.any{inside(f.basis.normalize(p),it)})continue
                    val mag=hypot(dx[i].toDouble(),dy[i].toDouble())
                    if(mag<=1e-6)continue
                    val agree=abs((dx[i]*n.x+dy[i]*n.y)/mag)
                    if(agree<.65)continue
                    val v=d+.6*(1-agree)
                    if(v<cost){cost=v;best=Hit(s,p,guide,hypot(p.x-guide.x,p.y-guide.y),agree)}
                }
            return best
        }
    }
    private fun independent(hits:List<Hit>,cell:Int):List<Hit>{
        val pixels=HashSet<Pair<Int,Int>>();val cells=HashSet<Triple<Int,Int,Int>>()
        return hits.sortedBy{it.distance+.6*(1-it.agreement)}.filter{
            val x=it.xy.x.toInt();val y=it.xy.y.toInt()
            pixels.add(x to y)&&cells.add(Triple(it.sample.source,x/cell,y/cell))
        }.sortedWith(compareBy({it.sample.source},{it.sample.vertex}))
    }
    private fun sectors(h:List<Hit>)=IntArray(16).also{a->h.forEach{a[it.sample.source*8+it.sample.sector]++}}
    private fun valid(h:List<Hit>):Boolean {
        val s=sectors(h)
        return h.size>=24&&s.take(8).count{it>0}>=6&&s.drop(8).count{it>0}>=6
    }
    private fun row(h:Hit)=JSONObject().put("sourceEyeIndex",h.sample.source)
        .put("sourceVertexIndex",h.sample.vertex).put("sector",h.sample.sector)
        .put("observedXpx",h.xy.x).put("observedYpx",h.xy.y)
        .put("projectedXpx",h.projected.x).put("projectedYpx",h.projected.y)
        .put("distancePx",h.distance).put("gradientNormalAgreement",h.agreement)
    private fun draw(f:Frame,r:Reference,h:List<Hit>,g:Mat,e:Mat,write:(String,Mat)->Unit):String{
        val p=r.samples.map{f.basis.map(it.p)}
        val l=(p.minOf{it.x}-10).toInt().coerceIn(0,g.cols()-1)
        val right=(p.maxOf{it.x}+10).roundToInt().coerceIn(l+1,g.cols())
        val top=(p.minOf{it.y}-10).toInt().coerceIn(0,g.rows()-1)
        val bot=(p.maxOf{it.y}+10).roundToInt().coerceIn(top+1,g.rows())
        val roi=Rect(l,top,right-l,bot-top)
        val panels=ArrayList<Mat>();val all=Mat()
        val path="diagnostics/face_rim_photo_anchor_%02d.png".format(java.util.Locale.US,f.index)
        try{
            for(src in listOf(g,e)){
                val crop=src.submat(roi);val big=Mat();val color=Mat()
                try{
                    Imgproc.resize(crop,big,Size(roi.width*5.0,roi.height*5.0),0.0,0.0,Imgproc.INTER_NEAREST)
                    Imgproc.cvtColor(big,color,Imgproc.COLOR_GRAY2BGR)
                    fun pt(v:V)=Point((v.x-l)*5+2,(v.y-top)*5+2)
                    for(v in p)Imgproc.circle(color,pt(v),1,Scalar(255.0,255.0,0.0),-1)
                    for(v in h)Imgproc.circle(color,pt(v.xy),5,Scalar(0.0,255.0,0.0),1)
                    panels.add(color)
                }finally{crop.release();big.release();if(color !in panels)color.release()}
            }
            Core.vconcat(panels,all);write(path,all)
        }finally{panels.forEach{it.release()};all.release()}
        return path
    }
    internal fun analyze(session:Video3dControlledWindow3250.Session3250,gray:List<Mat>,
        edges:List<Mat>,write:(String,Mat)->Unit):JSONObject{
        val out=JSONObject().put("method","WINNING_STILL_IRIS_BASIS_SINGLE_ANCHOR_LK_FB_EDGE")
            .put("metricAuthority",false).put("physicalIdentityConfirmed",false)
            .put("anatomicalSideAuthority",false).put("officialMeasurementsChanged",false)
        val r=session.facePhotoAnchor3250?:return out.put("status","NO_QUALIFIED_WINNING_STILL_ANCHOR")
        if(!session.illuminationCompleted3250)return out.put("status","INCOMPLETE_ILLUMINATION")
        out.put("precalToken",r.token).put("stillMirror",r.mirror).put("stillCoverage",r.coverage)
            .put("stillSectors",JSONArray(r.sectors)).put("anatomicalVetoPolygons",r.veto.size)
            .put("anatomicalVetoSource","STILL_LANDMARKS_TRANSFERRED_BY_IRIS_SIMILARITY")
            .put("noIndependentPoseFit",true).put("registration","IRIS_SIMILARITY_NOT_VERIFIED_CAMERA_HOMOGRAPHY")
        val fs=ArrayList<Frame>()
        for(i in session.frames3250.indices){
            val f=session.frames3250[i]
            val lm=session.landmarks3250.minByOrNull{abs(it.sensorNs3250-f.sensorNs3250)}?:continue
            val dt=abs(lm.sensorNs3250-f.sensorNs3250)
            if(dt>45_000_000L||session.frames3250.indices.minByOrNull{abs(session.frames3250[it].sensorNs3250-lm.sensorNs3250)}!=i)continue
            val a=V(lm.irisLeftX3250.toDouble(),lm.irisLeftY3250.toDouble())
            val b=V(lm.irisRightX3250.toDouble(),lm.irisRightY3250.toDouble())
            if(listOf(a,b).any{!it.x.isFinite()||!it.y.isFinite()||it.x<0||it.y<0||it.x>=gray[i].cols()||it.y>=gray[i].rows()})continue
            val basis=basis(a,b)?:continue
            fs.add(Frame(i,basis,dt))
        }
        val candidates=fs.map{f->
            val ev=Evidence(gray[f.index],edges[f.index])
            val radius=(f.basis.span/46*1.5).coerceIn(1.0,3.0)
            val hs=independent(r.samples.mapNotNull{s->
                val p=f.basis.map(s.p);ev.pick(s,f,r,p,radius,p,radius)
            },max(2,(f.basis.span/46*3).roundToInt()))
            val sec=sectors(hs)
            val balance=sec.count{it>0}/16.0
            val accuracy=hs.map{it.agreement*(1-it.distance/radius).coerceIn(0.0,1.0)}.average()
            Candidate(f,hs,if(hs.isEmpty())0.0 else balance*.6+accuracy*.4)
        }
        out.put("candidateFrames",JSONArray().apply{candidates.forEach{c->
            put(JSONObject().put("frameIndex",c.frame.index).put("score",c.score)
                .put("count",c.hits.size).put("valid",valid(c.hits))
                .put("sectors",JSONArray(sectors(c.hits).toList())))
        }})
        val winner=candidates.filter{valid(it.hits)}.maxByOrNull{it.score}
            ?:return out.put("status","NO_BALANCED_PHOTO_ANCHORED_FRAME")
        out.put("referenceFrame",winner.frame.index).put("referenceCount",winner.hits.size)
        val reports=JSONArray();val persistence=HashMap<Pair<Int,Int>,Int>()
        for(f in fs){
            val radius=(f.basis.span/46*1.5).coerceIn(1.0,3.0)
            val hs=if(f.index==winner.frame.index)winner.hits else {
                val ev=Evidence(gray[f.index],edges[f.index])
                val src=MatOfPoint2f(*winner.hits.map{Point(it.xy.x,it.xy.y)}.toTypedArray())
                val dst=MatOfPoint2f();val back=MatOfPoint2f()
                val st=MatOfByte();val sb=MatOfByte();val err=MatOfFloat();val eb=MatOfFloat()
                try {
                    Video.calcOpticalFlowPyrLK(gray[winner.frame.index],gray[f.index],src,dst,st,err)
                    Video.calcOpticalFlowPyrLK(gray[f.index],gray[winner.frame.index],dst,back,sb,eb)
                    val p=dst.toArray();val q=back.toArray();val a=st.toArray();val b=sb.toArray()
                    independent(winner.hits.mapIndexedNotNull{k,h->
                        if(k>=p.size||k>=q.size||k>=a.size||k>=b.size||a[k].toInt()==0||b[k].toInt()==0||
                            !p[k].x.isFinite()||!p[k].y.isFinite()||!q[k].x.isFinite()||!q[k].y.isFinite()||
                            hypot(q[k].x-h.xy.x,q[k].y-h.xy.y)>1.0)return@mapIndexedNotNull null
                        val predicted=f.basis.map(winner.frame.basis.normalize(h.xy))
                        if(hypot(p[k].x-predicted.x,p[k].y-predicted.y)>radius)return@mapIndexedNotNull null
                        val guide=f.basis.map(h.sample.p)
                        ev.pick(h.sample,f,r,V(p[k].x,p[k].y),radius,guide,2*radius)
                    },max(2,(f.basis.span/46*3).roundToInt()))
                }finally{src.release();dst.release();back.release();st.release();sb.release();err.release();eb.release()}
            }
            hs.forEach{val key=it.sample.source to it.sample.vertex;persistence[key]=(persistence[key]?:0)+1}
            val path=draw(f,r,hs,gray[f.index],edges[f.index],write)
            reports.put(JSONObject().put("frameIndex",f.index).put("landmarkDeltaNs",f.delta)
                .put("points",JSONArray(hs.map(::row))).put("count",hs.size)
                .put("sectors",JSONArray(sectors(hs).toList())).put("overlayPath",path))
            Log.i("FACE_PHOTO_ANCHOR3250","frame=${f.index} reference=${winner.frame.index} count=${hs.size} metricAuthority=false")
        }
        return out.put("status","PHOTO_ANCHORED_OBSERVED_CANDIDATES")
            .put("frames",reports).put("persistentAllFrames",persistence.values.count{it==fs.size})
            .put("framesAnalyzed",fs.size)
    }
}
