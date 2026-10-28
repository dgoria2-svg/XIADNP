package com.dg.precaldnp.vision

import android.graphics.PointF
import java.util.PriorityQueue
import kotlin.math.*

/** Consults image NMS; the explicit white/cyan selection keeps projected Precal provenance separate. */
object PrecalGuidedEvidence3250 {
    const val HALO_PX3250 = 4f
    const val RECOVERY_MIN_SCORE3250 = 30
    enum class Origin3250 { NONE, DNP, RECOVERED, PROJECTED_PRECAL }
    data class PointEvidence3250(val origin3250: Origin3250, val priorDistancePx3250: Float,
        val imageScore3250: Int, val gapId3250: Int)
    data class Pose3250(val txPx3250:Float,val tyPx3250:Float,val rotationDeg3250:Float,val lockedPxmm3250:Float)
    data class Frame3250(val width3250:Int,val height3250:Int,val roiLeft3250:Int,val roiTop3250:Int,
        val fitMaskU83250:ByteArray,val pose3250:Pose3250,val available3250:Boolean,val boundary3250:Boolean,
        val referenceVersion3250:String="CROSS65_BILATERAL_V1",
        val neutralPrecalMaskU83250:ByteArray?=null,
        val realFilOdRoi3250:List<PointF>?=null,
        val realFilOiRoi3250:List<PointF>?=null,
        val neutralFilOdRoi3250:List<PointF>?=null,
        val neutralFilOiRoi3250:List<PointF>?=null)
    data class PolylineEvidence3250(val points3250:List<PointEvidence3250>,val pose3250:Pose3250,
        val referenceVersion3250:String="CROSS65_BILATERAL_V1") {
        fun segment3250(index:Int):SegmentEvidence3250? =
            if(index>=0&&index+1<points3250.size)SegmentEvidence3250(points3250[index],points3250[index+1],pose3250)else null
    }
    data class SegmentEvidence3250(val a3250:PointEvidence3250,val b3250:PointEvidence3250,val pose3250:Pose3250)
    fun prepareRegistered3250(frame:Frame3250?,left:Int,top:Int,w:Int,h:Int,direct:ByteArray,nms:ByteArray,
        angles:FloatArray,hard:ByteArray?):Result3250? {
        if(frame==null||!frame.available3250||frame.boundary3250||
            frame.referenceVersion3250!="CROSS65_BILATERAL_V1"||nms.size!=direct.size)return null
        val mask=cropMask3250(frame.fitMaskU83250,frame.width3250,frame.height3250,
            frame.roiLeft3250,frame.roiTop3250,left,top,w,h)
        if(mask.count{it.toInt()!=0}<8)return null
        return prepare3250(w,h,direct,nms,angles,mask,hard)
    }
    data class PlacedResult3250(val left3250:Int,val top3250:Int,val result3250:Result3250)
    /** The exact white/green + cyan selection shown by the bilateral evidence panel. */
    fun selectionBand3250(frame:Frame3250,images:List<PlacedResult3250>):Result3250 {
        require(images.isNotEmpty())
        val w=frame.width3250;val h=frame.height3250;val n=w*h
        require(w>0&&h>0&&frame.fitMaskU83250.size==n)
        val edge=ByteArray(n);val origins=ByteArray(n);val distances=FloatArray(n){Float.POSITIVE_INFINITY}
        val scores=ByteArray(n);val gaps=IntArray(n){-1};val rejected=ByteArray(n)
        val cyan=frame.fitMaskU83250.copyOf()
        for(placed in images) {
            val image=placed.result3250
            for(i in image.edgeU83250.indices) {
                val x=placed.left3250+i%image.width3250-frame.roiLeft3250
                val y=placed.top3250+i/image.width3250-frame.roiTop3250
                if(x !in 0 until w||y !in 0 until h)continue
                val k=y*w+x;val origin=image.origins3250[i].toInt()
                if(origin==1||(origin==2&&origins[k].toInt()==0)) {
                    origins[k]=origin.toByte();distances[k]=image.priorDistancePx3250[i]
                    scores[k]=image.imageScores3250[i];gaps[k]=image.gapIds3250[i]
                }
                if(image.priorOnlyU83250[i].toInt()==0)cyan[k]=0
                if(image.rejectedU83250[i].toInt()!=0)rejected[k]=255.toByte()
            }
        }
        for(i in 0 until n) {
            if(origins[i].toInt()==0&&cyan[i].toInt()!=0) {
                origins[i]=3;distances[i]=0f
            }
            if(origins[i].toInt()!=0)edge[i]=255.toByte()
        }
        return Result3250(w,h,edge,origins,distances,scores,gaps,rejected,cyan)
    }
    fun cropResult3250(source:Result3250,sourceLeft:Int,sourceTop:Int,left:Int,top:Int,w:Int,h:Int):Result3250 {
        require(w>0&&h>0)
        val n=w*h;val edge=ByteArray(n);val origins=ByteArray(n);val scores=ByteArray(n)
        val distances=FloatArray(n){Float.POSITIVE_INFINITY};val gaps=IntArray(n){-1}
        val rejected=ByteArray(n);val cyan=ByteArray(n)
        for(i in 0 until n) {
            val x=left+i%w-sourceLeft;val y=top+i/w-sourceTop
            if(x !in 0 until source.width3250||y !in 0 until source.height3250)continue
            val j=y*source.width3250+x
            edge[i]=source.edgeU83250[j];origins[i]=source.origins3250[j];scores[i]=source.imageScores3250[j]
            distances[i]=source.priorDistancePx3250[j];gaps[i]=source.gapIds3250[j]
            rejected[i]=source.rejectedU83250[j];cyan[i]=source.priorOnlyU83250[j]
        }
        return Result3250(w,h,edge,origins,distances,scores,gaps,rejected,cyan)
    }
    data class Result3250(val width3250: Int, val height3250: Int, val edgeU83250: ByteArray,
        val origins3250: ByteArray, val priorDistancePx3250: FloatArray, val imageScores3250: ByteArray,
        val gapIds3250: IntArray, val rejectedU83250: ByteArray, val priorOnlyU83250: ByteArray) {
        fun point3250(x: Int, y: Int): PointEvidence3250 {
            val i = y * width3250 + x
            return PointEvidence3250(Origin3250.entries[origins3250[i].toInt()], priorDistancePx3250[i],
                imageScores3250[i].toInt() and 255, gapIds3250[i])
        }
    }
    fun prepare3250(w: Int, h: Int, direct: ByteArray, nms: ByteArray, angles: FloatArray,
        mask: ByteArray, hard: ByteArray? = null): Result3250 {
        require(w > 0 && h > 0 && w.toLong()*h == direct.size.toLong())
        val n = direct.size
        require(nms.size == n && angles.size == n && mask.size == n && (hard == null || hard.size == n))
        val distance = FloatArray(n) { Float.POSITIVE_INFINITY }
        val radius = ceil(HALO_PX3250).toInt()
        for (i in 0 until n) if (mask[i].toInt() != 0) {
            val x=i%w; val y=i/w
            for (dy in -radius..radius) for (dx in -radius..radius) {
                val xx=x+dx; val yy=y+dy; val d=hypot(dx.toFloat(),dy.toFloat())
                if (xx in 0 until w && yy in 0 until h && d<=HALO_PX3250) {
                    val j=yy*w+xx; if(d<distance[j])distance[j]=d
                }
            }
        }
        val edge = ByteArray(n); val origins=ByteArray(n); val rejected=ByteArray(n)
        val gaps=IntArray(n) { -1 }
        val weak=BooleanArray(n)
        for(i in 0 until n) {
            val allowed=distance[i]<=HALO_PX3250 && (hard==null || hard[i].toInt()==0)
            if(direct[i].toInt()!=0) {
                if(allowed){edge[i]=255.toByte();origins[i]=1}else rejected[i]=255.toByte()
            } else weak[i]=allowed && (nms[i].toInt() and 255)>=RECOVERY_MIN_SCORE3250 && angles[i].isFinite()
        }
        // The gradient is normal to the edge. Require both normal agreement and tangential travel.
        val nx=FloatArray(n); val ny=FloatArray(n)
        for(i in 0 until n) if(angles[i].isFinite()) {
            val a=Math.toRadians(angles[i].toDouble());nx[i]=cos(a).toFloat();ny[i]=sin(a).toFloat()
        }
        fun connected(a:Int,b:Int):Boolean {
            if(!angles[a].isFinite() || !angles[b].isFinite())return false
            if(abs(nx[a]*nx[b]+ny[a]*ny[b])<.5735764f)return false
            val dx=(b%w-a%w).toFloat();val dy=(b/w-a/w).toFloat();val length=hypot(dx,dy)
            return length>0 && abs(nx[a]*dx+ny[a]*dy)/length<=.8191521f &&
                abs(nx[b]*dx+ny[b]*dy)/length<=.8191521f
        }
        fun neighbors(i:Int, visit:(Int)->Unit) {
            val x=i%w;val y=i/w
            for(dy in -1..1)for(dx in -1..1) {
                if(dx==0&&dy==0)continue
                val xx=x+dx;val yy=y+dy
                if(xx in 0 until w&&yy in 0 until h)visit(yy*w+xx)
            }
        }
        val componentOf=IntArray(n){-1};val queue=IntArray(n)
        val costs=DoubleArray(n){Double.POSITIVE_INFINITY};val parents=IntArray(n){-1};val labels=IntArray(n){-1}
        data class Node(val pixel:Int,val cost:Double)
        data class Bridge(val a:Int,val b:Int,val cost:Double)
        var componentId=0
        for(start in 0 until n) {
            if(!weak[start]||componentOf[start]>=0)continue
            val id=componentId++;var head=0;var tail=1;queue[0]=start;componentOf[start]=id
            val component=ArrayList<Int>();val anchors=LinkedHashSet<Int>()
            while(head<tail) {
                val i=queue[head++];component+=i
                neighbors(i){j->if(connected(i,j)) {
                    if(weak[j]&&componentOf[j]<0){componentOf[j]=id;queue[tail++]=j}
                    if(origins[j].toInt()==1)anchors+=j
                }}
            }
            if(anchors.size<2)continue
            // Group only the observed ends adjacent to THIS gap. A rim can be connected elsewhere.
            val anchorLabels=HashMap<Int,Int>();var labelCount=0
            for(anchor in anchors) {
                if(anchor in anchorLabels)continue
                val label=labelCount++;head=0;tail=1;queue[0]=anchor;anchorLabels[anchor]=label
                while(head<tail){val i=queue[head++];neighbors(i){j->
                    if(j in anchors&&j !in anchorLabels&&connected(i,j)){anchorLabels[j]=label;queue[tail++]=j}
                }}
            }
            if(labelCount<2)continue
            val nodes=component+anchors
            for(i in nodes){costs[i]=Double.POSITIVE_INFINITY;parents[i]=-1;labels[i]=-1}
            val frontier=PriorityQueue<Node>(compareBy<Node>{it.cost}.thenBy{it.pixel})
            for((i,label)in anchorLabels){costs[i]=0.0;labels[i]=label;frontier+=Node(i,0.0)}
            fun edgeCost(a:Int,b:Int):Double {
                val length=hypot((b%w-a%w).toDouble(),(b/w-a/w).toDouble())
                val score=min(nms[a].toInt() and 255,nms[b].toInt() and 255)
                return length*(1.0+max(0,60-score)/30.0+.25*max(distance[a],distance[b])/HALO_PX3250)
            }
            while(frontier.isNotEmpty()) {
                val node=frontier.remove();val i=node.pixel
                if(node.cost>costs[i]+1e-9)continue
                neighbors(i){j->if((componentOf[j]==id||j in anchors)&&connected(i,j)) {
                    val cost=node.cost+edgeCost(i,j)
                    if(cost<costs[j]-1e-9){costs[j]=cost;parents[j]=i;labels[j]=labels[i];frontier+=Node(j,cost)}
                }}
            }
            val bridges=HashMap<Long,Bridge>()
            for(i in nodes)neighbors(i){j->
                if((componentOf[j]==id||j in anchors)&&labels[i]>=0&&labels[j]>=0&&labels[i]!=labels[j]&&connected(i,j)) {
                    val a=min(labels[i],labels[j]);val b=max(labels[i],labels[j]);val key=(a.toLong() shl 32) or b.toLong()
                    val cost=costs[i]+edgeCost(i,j)+costs[j];val previous=bridges[key]
                    if(previous==null||cost<previous.cost)bridges[key]=Bridge(i,j,cost)
                }
            }
            fun recoverPath(from:Int) {
                var i=from
                while(i>=0) {
                    if(componentOf[i]==id){edge[i]=255.toByte();origins[i]=2;gaps[i]=id}
                    i=parents[i]
                }
            }
            // Keep only paths connecting two distinct observed ends, not every weak connected branch.
            for(bridge in bridges.values){recoverPath(bridge.a);recoverPath(bridge.b)}
        }
        val priorOnly=ByteArray(n)
        for(i in 0 until n)if(mask[i].toInt()!=0) {
            val x=i%w;val y=i/w;var found=false
            for(dy in -2..2)for(dx in -2..2) {
                if(dx*dx+dy*dy>4)continue
                val xx=x+dx;val yy=y+dy
                if(xx in 0 until w&&yy in 0 until h&&edge[yy*w+xx].toInt()!=0)found=true
            }
            if(!found)priorOnly[i]=255.toByte()
        }
        return Result3250(w,h,edge,origins,distance,nms.copyOf(),gaps,rejected,priorOnly)
    }
    fun cropMask3250(mask: ByteArray, sourceW: Int, sourceH: Int, sourceLeft: Int, sourceTop: Int,
        targetLeft: Int, targetTop: Int, targetW: Int, targetH: Int): ByteArray {
        require(sourceW>0&&sourceH>0&&sourceW.toLong()*sourceH==mask.size.toLong()&&targetW>0&&targetH>0)
        return ByteArray(targetW*targetH) { i->
            val x=targetLeft+i%targetW-sourceLeft;val y=targetTop+i/targetW-sourceTop
            if(x in 0 until sourceW&&y in 0 until sourceH)mask[y*sourceW+x] else 0
        }
    }
}
