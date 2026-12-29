package com.dg.precaldnp.ui

import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.camera.core.Camera
import java.util.concurrent.Executor

/**
 * Explicit, bounded torch illumination for both controlled Video3D windows.
 * Main-thread-only. A failed torch never produces unlit Video3D evidence.
 * Torch must be confirmed OFF before the official still/flash is requested.
 */
internal class Video3dTorchGuard3250(
    private val stage3250: String,
    private val host3250: View
) {
    private val TAG3250="VIDEO3D_LIGHT3250"
    private val executor3250=Executor { command3250 -> host3250.post(command3250) }
    private var generation3250=0
    private var camera3250: Camera?=null
    private var safety3250: Runnable?=null
    private var warmup3250: Runnable?=null
    private var active3250=false
    private var started3250=0L

    private fun clearTimers3250() {
        safety3250?.let { host3250.removeCallbacks(it) }
        warmup3250?.let { host3250.removeCallbacks(it) }
        safety3250=null
        warmup3250=null
    }

    /** onReady fires only AFTER CameraX confirms ON plus stage-specific warmup. */
    fun start3250(onReady3250:()->Unit,onFailure3250:(String)->Unit,cameraInput3250:Camera?) {
        cancel3250("restart")
        val cam3250=cameraInput3250
        if(cam3250==null || !cam3250.cameraInfo.hasFlashUnit()) {
            val reason3250="TORCH_HARDWARE_UNAVAILABLE"
            Log.e(TAG3250,"stage=$stage3250 phase=VIDEO_SKIP reason=$reason3250")
            onFailure3250(reason3250)
            return
        }
        val ticket3250=++generation3250
        camera3250=cam3250
        started3250=SystemClock.uptimeMillis()
        active3250=true
        // PRECAL: operator-guided movement can take up to 12s; FACE remains 1s.
        // This is a recording watchdog, not a guarantee of physical LED off latency.
        val timeout3250=if(stage3250=="PRECAL") PrecalLateralMotionGuide3250.MAX_WINDOW_MS3250 + 2000L else 2000L
        val watchdog3250=Runnable {
            if(ticket3250!=generation3250||!active3250)return@Runnable
            Log.e(TAG3250,"stage=$stage3250 phase=WATCHDOG reason=TORCH_TIMEOUT_${timeout3250}_MS")
            active3250=false
            clearTimers3250()
            generation3250++
            // A failed session is not silently treated as illuminated.
            cam3250.cameraControl.enableTorch(false)
            onFailure3250("TORCH_WATCHDOG")
        }
        safety3250=watchdog3250
        host3250.postDelayed(watchdog3250,timeout3250)
        val future3250=cam3250.cameraControl.enableTorch(true)
        future3250.addListener({
            if(ticket3250!=generation3250 || !active3250)return@addListener
            try {
                future3250.get()
                Log.i(TAG3250,"stage=$stage3250 phase=TORCH_ON_CONFIRMED")
                fun warmUp3250() {
                    if(ticket3250!=generation3250 || !active3250)return
                    val delay3250=if(stage3250=="PRECAL") 500L else 120L
                    val warm3250=Runnable {
                        if(ticket3250!=generation3250 || !active3250)return@Runnable
                        Log.i(TAG3250,"stage=$stage3250 phase=VIDEO_LIGHT_READY warmupMs=$delay3250")
                        onReady3250()
                    }
                    warmup3250=warm3250
                    host3250.postDelayed(warm3250,delay3250)
                }
                if(stage3250=="PRECAL" && cam3250.cameraInfo.isTorchStrengthSupported) {
                    val max3250=cam3250.cameraInfo.maxTorchStrengthLevel
                    val strength3250=cam3250.cameraControl.setTorchStrengthLevel(max3250)
                    strength3250.addListener({
                        if(ticket3250!=generation3250 || !active3250)return@addListener
                        try {
                            strength3250.get()
                            Log.i(TAG3250,"stage=$stage3250 phase=TORCH_STRENGTH_CONFIRMED level=$max3250")
                        } catch(error3250:Exception) {
                            Log.w(TAG3250,"stage=$stage3250 phase=TORCH_STRENGTH_FAILED usingDefault=true",error3250)
                        }
                        warmUp3250()
                    },executor3250)
                } else {
                    if(stage3250=="PRECAL") Log.i(TAG3250,"stage=$stage3250 phase=TORCH_STRENGTH_UNSUPPORTED usingDefault=true")
                    warmUp3250()
                }
            } catch(error3250:Exception) {
                Log.e(TAG3250,"stage=$stage3250 phase=TORCH_ON_FAILED cause=${error3250.message}",error3250)
                active3250=false
                clearTimers3250()
                generation3250++
                cam3250.cameraControl.enableTorch(false)
                onFailure3250("TORCH_ON_FAILED_${error3250.javaClass.simpleName}")
            }
        },executor3250)
    }

    /** The still capture callback is gated by successful torch OFF confirmation. */
    fun finish3250(onOff3250:()->Unit,onOffFailed3250:(String)->Unit) {
        val cam3250=camera3250
        val token3250=++generation3250
        active3250=false
        clearTimers3250()
        if(cam3250==null) {
            onOffFailed3250("TORCH_CAMERA_MISSING_AT_OFF")
            return
        }
        val future3250=cam3250.cameraControl.enableTorch(false)
        future3250.addListener({
            if(token3250!=generation3250)return@addListener
            try {
                future3250.get()
                camera3250=null
                Log.i(TAG3250,"stage=$stage3250 phase=TORCH_OFF_CONFIRMED elapsedMs=${SystemClock.uptimeMillis()-started3250}")
                onOff3250()
            } catch(error3250:Exception) {
                Log.e(TAG3250,"stage=$stage3250 phase=TORCH_OFF_FAILED cause=${error3250.message}",error3250)
                onOffFailed3250("TORCH_OFF_FAILED_${error3250.javaClass.simpleName}")
            }
        },executor3250)
    }

    /** Lifecycle cleanup invalidates all outstanding async callbacks. */
    fun cancel3250(reason3250:String) {
        generation3250++
        clearTimers3250()
        active3250=false
        val cam3250=camera3250
        camera3250=null
        if(cam3250!=null) {
            runCatching { cam3250.cameraControl.enableTorch(false) }
                .onFailure { Log.e(TAG3250,"stage=$stage3250 phase=CANCEL_OFF_FAILED reason=$reason3250",it) }
            Log.i(TAG3250,"stage=$stage3250 phase=CANCEL reason=$reason3250")
        }
    }
}
