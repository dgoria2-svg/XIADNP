package com.dg.precaldnp.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.acos

/** PRECAL sweep only; acceleration is never integrated into metric Z. */
internal class Video3dImuCapture3250 {
    data class Sample(val type:Int,val ns:Long,val values:FloatArray,val accuracy:Int)
    data class Snapshot(val realtimeCamera:Boolean,val registered:List<Int>,val samples:List<Sample>) {
        fun nearest(type:Int,ns:Long):Sample? {
            if(!realtimeCamera)return null
            return samples.asSequence().filter{it.type==type}
                .minByOrNull{abs(it.ns-ns)}?.takeIf{abs(it.ns-ns)<=25_000_000L}
        }
        fun rotation(ns:Long):DoubleArray? {
            val s=nearest(Sensor.TYPE_GAME_ROTATION_VECTOR,ns)?:return null
            if(s.values.size<3)return null
            val r=FloatArray(9)
            SensorManager.getRotationMatrixFromVector(r,s.values)
            return DoubleArray(9){r[it].toDouble()}.takeIf{it.all{v->v.isFinite()}}
        }
        fun toJson():JSONObject=JSONObject()
            .put("cameraTimestampComparableToElapsedRealtime",realtimeCamera)
            .put("registeredAndroidSensorTypes",JSONArray(registered))
            .put("samples",JSONArray().apply{
                samples.forEach{s->put(JSONObject().put("type",s.type)
                    .put("timestampNs",s.ns).put("accuracy",s.accuracy)
                    .put("values",JSONArray().apply{s.values.forEach{put(it.toDouble())}}))}
            })
            .put("typeLegend","1=accel m/s2; 4=gyro rad/s; 10=linear accel m/s2; 15=game rotation vector")
            .put("positionFromAcceleration",false).put("metricAuthority",false)
    }
    private val lock=Any()
    private var manager:SensorManager?=null
    private var active=false
    private var realtime=false
    private val samples=ArrayList<Sample>()
    private val registered=ArrayList<Int>()
    private val listener=object:SensorEventListener{
        override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int){}
        override fun onSensorChanged(event:SensorEvent){
            synchronized(lock){
                if(active&&samples.size<12000&&event.values.all{it.isFinite()})
                    samples.add(Sample(event.sensor.type,event.timestamp,event.values.copyOf(),event.accuracy))
            }
        }
    }
    fun start(ctx:Context,realtimeCamera:Boolean) {
        stop()
        synchronized(lock){
            realtime=realtimeCamera
            samples.clear();registered.clear();active=true
            val m=ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            manager=m
            if(m!=null)for(type in intArrayOf(Sensor.TYPE_ACCELEROMETER,Sensor.TYPE_GYROSCOPE,
                Sensor.TYPE_LINEAR_ACCELERATION,Sensor.TYPE_GAME_ROTATION_VECTOR)){
                runCatching {
                    val s=m.getDefaultSensor(type)
                    if(s!=null&&m.registerListener(listener,s,10000))registered.add(type)
                }
            }
        }
    }
    fun stop():Snapshot=synchronized(lock){
        active=false
        manager?.let{runCatching{it.unregisterListener(listener)}}
        manager=null
        Snapshot(realtime,registered.toList(),samples.toList()).also{
            registered.clear();samples.clear();realtime=false
        }
    }
    companion object {
        // Relative angle magnitude is invariant to fixed mounting.
        fun relativeAngle(a:DoubleArray,b:DoubleArray):Double {
            if(a.size!=9||b.size!=9)return Double.NaN
            val trace=a.indices.sumOf{a[it]*b[it]}
            return Math.toDegrees(acos(((trace-1.0)*0.5).coerceIn(-1.0,1.0)))
        }
    }
}
