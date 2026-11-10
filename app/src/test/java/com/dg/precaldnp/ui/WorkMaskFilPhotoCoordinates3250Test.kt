package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs

/**
 * Regression for the Nov 10 optical Y-up -> camera Y-down mismatch.
 * The original Precal trace mask is already in pixels Y-down.
 * Official FIL, BOX, bridge and OMA use their existing metric conventions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class WorkMaskFilPhotoCoordinates3250Test {
    private fun near(actual:Float,expected:Float,tolerance:Float=.0005f) {
        check(abs(actual-expected)<tolerance) {
            "expected $expected, actual $actual"
        }
    }
    private fun placement(mirrored:Boolean=false,angle:Float=0f) =
        PrecalFrontalPrior3250.Fit3250(
            center3250=PrecalFrontalPrior3250.Point3250(400f,300f),
            angleRad3250=angle,
            mirrored3250=mirrored,
            support3250=1f
        )

    @Test fun opticalTopMustAppearAboveOpticalBottomInBitmap() {
        // Optical Y increases upwards; bitmap Y increases downwards.
        val top=WorkMaskFilPhotoCoordinates3250.project3250(
            PointF(1f,12f),0f,0f,5f,placement())
        val bottom=WorkMaskFilPhotoCoordinates3250.project3250(
            PointF(1f,-9f),0f,0f,5f,placement())
        near(top.x,405f);near(bottom.x,405f)
        near(top.y,240f);near(bottom.y,345f)
        check(top.y<bottom.y)
    }

    @Test fun mirroredEyeChangesOnlyHorizontalDirection() {
        val vertex=PointF(4f,7f)
        val right=WorkMaskFilPhotoCoordinates3250.project3250(
            vertex,0f,0f,5f,placement(false))
        val left=WorkMaskFilPhotoCoordinates3250.project3250(
            vertex,0f,0f,5f,placement(true))
        near(right.x,420f);near(left.x,380f)
        near(right.y,265f);near(left.y,265f)
    }

    @Test fun reflectionHappensBeforeCameraRotation() {
        val rotated=WorkMaskFilPhotoCoordinates3250.project3250(
            PointF(0f,5f),0f,0f,4f,placement(angle=(PI/2).toFloat()))
        // Optical top (+Y) becomes bitmap up (-Y) first;
        // a positive camera rotation then takes it towards bitmap right.
        near(rotated.x,420f,.002f)
        near(rotated.y,300f,.002f)
    }

    @Test fun sameProjectedVerticesPreserveMeasuredBoxAndTopBottom() {
        val shape=listOf(
            PointF(-25f,-16f),PointF(24f,-13f),
            PointF(27f,9f),PointF(10f,21f),
            PointF(-15f,18f)
        )
        val shown=shape.map { WorkMaskFilPhotoCoordinates3250.project3250(
            it,0f,0f,4f,placement()) }
        val topOptical=shape.maxBy {it.y}
        val bottomOptical=shape.minBy {it.y}
        val topScreen=WorkMaskFilPhotoCoordinates3250.project3250(
            topOptical,0f,0f,4f,placement())
        val bottomScreen=WorkMaskFilPhotoCoordinates3250.project3250(
            bottomOptical,0f,0f,4f,placement())
        near(topScreen.y,shown.minOf {it.y})
        near(bottomScreen.y,shown.maxOf {it.y})
        near((shown.maxOf{it.x}-shown.minOf{it.x})/4f,52f)
        near((shown.maxOf{it.y}-shown.minOf{it.y})/4f,37f)
    }
}
