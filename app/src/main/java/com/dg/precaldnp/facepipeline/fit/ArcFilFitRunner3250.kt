package com.dg.precaldnp.facepipeline.fit

import com.dg.precaldnp.facepipeline.prefit.EyePrefit3250
import com.dg.precaldnp.vision.PolyArcFilFit3250

object ArcFilFitRunner3250 {
    data class Config3250(
        val maxDxFromSeedPx3250: Float,
        val maxDyFromSeedPx3250: Float,
        val maxRotFromSeedDeg3250: Float,
        val maxScaleDelta3250: Float,
        val maxSupportPoints3250: Int,
        val maxFilSamples3250: Int,
        val timeoutMs3250: Long
    )

    fun runValidated3250(
        prefit3250: EyePrefit3250,
        config3250: Config3250,
        estimateAvailable3250: Boolean
    ): EyeFitResult3250 {
        val result3250 = runWithTimeout3250(prefit3250, config3250)
        return FinalFitValidator3250.validate3250(
            eyeLabel3250 = prefit3250.eyeLabel3250,
            result3250 = result3250,
            estimateAvailable3250 = estimateAvailable3250
        )
    }

    private fun runWithTimeout3250(
        prefit3250: EyePrefit3250,
        config3250: Config3250
    ): PolyArcFilFit3250.Result3250 {
        val executor3250 = java.util.concurrent.Executors.newSingleThreadExecutor()
        val future3250 = executor3250.submit<PolyArcFilFit3250.Result3250> {
            PolyArcFilFit3250.fit3250(
                PolyArcFilFit3250.Input3250(
                    filLocal3250 = prefit3250.filLocal3250,
                    observedPolys3250 = prefit3250.observedPolys3250,
                    posePolys3250 = prefit3250.posePolys3250,
                    roiW3250 = prefit3250.roiW3250,
                    roiH3250 = prefit3250.roiH3250,
                    roiLeft3250 = prefit3250.roiLeft3250,
                    roiTop3250 = prefit3250.roiTop3250,
                    pxPerMmSeed3250 = prefit3250.pxPerMmSeed3250,
                    filHboxMm3250 = prefit3250.filHboxMm3250,
                    isLeftEyeInPhoto3250 = prefit3250.isLeftEyeInPhoto3250,
                    eyeLabel3250 = prefit3250.eyeLabel3250.wireName3250,
                    pupilLocal3250 = prefit3250.pupilLocal3250,
                    skinMaskRoiU83250 = null,
                    anatomyMaskRoiU83250 = null,
                    supportWeightRoiU83250 = null,
                    seedDx3250 = 0f,
                    seedDy3250 = 0f,
                    seedAccepted3250 = prefit3250.seedAccepted3250,
                    usedInnerOnly3250 = prefit3250.usedInnerOnly3250,
                    usedLockedLocal3250 = prefit3250.usedLockedLocal3250,
                    maxDxFromSeedPx3250 = config3250.maxDxFromSeedPx3250,
                    maxDyFromSeedPx3250 = config3250.maxDyFromSeedPx3250,
                    maxRotFromSeedDeg3250 = config3250.maxRotFromSeedDeg3250,
                    maxScaleDelta3250 = config3250.maxScaleDelta3250,
                    maxSupportPoints3250 = config3250.maxSupportPoints3250,
                    maxFilSamples3250 = config3250.maxFilSamples3250
                )
            )
        }
        return try {
            future3250.get(config3250.timeoutMs3250, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (t3250: java.util.concurrent.TimeoutException) {
            future3250.cancel(true)
            skipped3250("arcfit_timeout_${config3250.timeoutMs3250}ms")
        } catch (t3250: java.util.concurrent.ExecutionException) {
            throw (t3250.cause ?: t3250)
        } finally {
            executor3250.shutdownNow()
        }
    }

    fun skipped3250(reason3250: String): PolyArcFilFit3250.Result3250 =
        PolyArcFilFit3250.Result3250(
            dx3250 = 0f,
            dy3250 = 0f,
            thetaDeg3250 = 0f,
            score3250 = 0f,
            supportGlobal3250 = 0f,
            supportTop3250 = 0f,
            supportBottom3250 = 0f,
            supportNasal3250 = 0f,
            supportTemporal3250 = 0f,
            medianDist3250 = 999f,
            p90Dist3250 = 999f,
            maxGapDeg3250 = 360f,
            accepted3250 = false,
            partial3250 = false,
            reason3250 = reason3250,
            fittedFilLocal3250 = emptyList(),
            samples3250 = emptyList()
        )
}
