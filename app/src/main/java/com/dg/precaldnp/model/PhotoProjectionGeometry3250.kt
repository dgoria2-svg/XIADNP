package com.dg.precaldnp.model

import java.io.Serializable

data class PhotoProjectionGeometry3250(

    val cameraId3250: String,

    // K original del sensor
    val fxPx3250: Double,
    val fyPx3250: Double,
    val cxPx3250: Double,
    val cyPx3250: Double,
    val skewPx3250: Double,

    val sensorWidthPx3250: Int,
    val sensorHeightPx3250: Int,
    val captureRotationDeg3250: Int,

    val decodedWidthPx3250: Int,
    val decodedHeightPx3250: Int,

    // K usada realmente por solvePnP, en decoded
    val fxDecodedPx3250: Double,
    val fyDecodedPx3250: Double,
    val cxDecodedPx3250: Double,
    val cyDecodedPx3250: Double,

    // H decoded -> rectificado
    val homographyDecodedToRectified3250: DoubleArray,

    // Pose del centro físico del papel -> cámara
    val rotationPaperToCamera3250: DoubleArray,
    val txPaperToCameraMm3250: Double,
    val tyPaperToCameraMm3250: Double,
    val tzPaperToCameraMm3250: Double,

    // Posición del origen físico del papel dentro del rectificado
    val paperOriginRectifiedXPx3250: Double,
    val paperOriginRectifiedYPx3250: Double,

    // Escala física del plano rectificado
    val pxPerMmRectifiedX3250: Double,
    val pxPerMmRectifiedY3250: Double,
    val filCenterOffsetPaperXMm3250: Double,
    val filCenterOffsetPaperYMm3250: Double,

    val reprojectionErrorPx3250: Double,

    val valid3250: Boolean

) : Serializable
