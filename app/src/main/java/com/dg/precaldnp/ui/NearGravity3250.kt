package com.dg.precaldnp.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.abs

/** Only time-aligned gravity can turn camera-relative pitch into head inclination. */
internal class NearGravity3250 : SensorEventListener {
    private var manager: SensorManager? = null
    private var rotation = Surface.ROTATION_0
    private val samples = ArrayDeque<Pair<Long,DoubleArray>>()

    fun start(context: Context, displayRotation: Int) {
        stop()
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val gravity = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: return
        rotation = displayRotation
        if (sm.registerListener(this,gravity,SensorManager.SENSOR_DELAY_GAME)) manager = sm
    }

    @Synchronized
    fun stop() {
        manager?.unregisterListener(this)
        manager = null
        samples.clear()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    @Synchronized
    override fun onSensorChanged(event: SensorEvent) {
        if (manager == null || event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) return
        val x = event.values[0].toDouble()
        val y = event.values[1].toDouble()
        val z = event.values[2].toDouble()
        val up = when (rotation) {
            Surface.ROTATION_90 -> doubleArrayOf(y,-x,z)
            Surface.ROTATION_180 -> doubleArrayOf(-x,-y,z)
            Surface.ROTATION_270 -> doubleArrayOf(-y,x,z)
            else -> doubleArrayOf(x,y,z)
        }
        samples.addLast(event.timestamp to up)
        while (samples.size > 512) samples.removeFirst()
    }

    @Synchronized
    fun nearest(ns: Long): DoubleArray? = samples.minByOrNull { abs(it.first-ns) }
        ?.takeIf { abs(it.first-ns) <= 50_000_000L }?.second
}
