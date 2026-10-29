package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.*

/**
 * Auditoria PRE-POLILINEA: binario Precal vs binario RGB FaceCapture.
 *
 * FUENTE: los radios Precal nacieron de las dos cruces impresas. Sus puntos
 * seleccionados se conservan en el orden radial original (null = hueco).
 * CARA: se barre el binario RGB genuino desde las pupilas REALES, sin utilizar
 * IrisRadialHole, MULTIHIT, findContours ni pixeles sintetizados por Precal.
 *
 * La NORMALIZACION no hace coincidir los indices angulares de las cruces:
 * para cada pose proyecta cada punto Precal al rostro y vuelve a interceptar
 * el contorno desde la pupila. Solo entonces compara los dos perfiles r(theta).
 * Una UNICA traslacion/giro gobierna OD y OI. La escala viene del
 * proyector fijo elegido; el matcher NUNCA la optimiza.
 *
 * La clase no modifica binarios ni devuelve geometria con autoridad.
 */
object PrecalBinaryRadialPose3250 {
    const val RAYS3250 = 800
    private val STEP3250 = 2.0 * PI / RAYS3250
    private val COS3250 = FloatArray(RAYS3250) { cos(it * STEP3250).toFloat() }
    private val SIN3250 = FloatArray(RAYS3250) { sin(it * STEP3250).toFloat() }
    private const val MIN_RUN3250 = 12

    data class Pose3250(
        val tx3250: Float = 0f,
        val ty3250: Float = 0f,
        val rotation3250: Float = 0f
    )
    data class EyeProfile3250(
        val coverage3250: Float,
        val bottomCoverage3250: Float,
        val topCoverage3250: Float,
        val matchedRays3250: Int,
        val acceptedRuns3250: Int,
        val bottomRuns3250: Int,
        val meanErrorPx3250: Float,
        val expectedRadii3250: FloatArray,
        val matchedRadii3250: FloatArray,
        val continuous3250: BooleanArray
    )
    data class Probe3250(
        val od3250: EyeProfile3250,
        val oi3250: EyeProfile3250,
        val balancedScore3250: Float
    )
    data class Result3250(
        val initial3250: Probe3250,
        val best3250: Probe3250,
        val pose3250: Pose3250,
        val considered3250: Int,
        val accepted3250: Boolean,
        val boundary3250: Boolean,
        val excludedPixels3250: Int,
        val rawPixels3250: Int,
        val note3250: String = "audit_only_pre_polyline_no_projected_pixels"
    )


    /** Read-only replay of the already chosen pose. This does not alter audit3250. */
    data class DiagnosticRay3250(
        val eye3250: String, val stage3250: String, val index3250: Int,
        val sector3250: String, val expected3250: Float,
        val candidates3250: FloatArray, val nearest3250: Float,
        val first3250: Float, val residual3250: Float, val weight3250: Float,
        val within3250: Boolean, val continuous3250: Boolean,
        val firstCongruent3250: Boolean, val firstState3250: String
    )
    data class Diagnostic3250(
        val rows3250: List<DiagnosticRay3250>,
        val summary3250: String,
        val csv3250: String
    )

    fun diagnoseFrozen3250(
        observedBinary3250: ByteArray, veto3250: ByteArray?,
        w3250: Int, h3250: Int, pupilOd3250: Point3250, pupilOi3250: Point3250,
        sourceOdProjected3250: List<Point3250?>,
        sourceOiProjected3250: List<Point3250?>,
        ppm3250: Float, winner3250: Result3250,
        toleranceMm3250: Float = .3f
    ): Diagnostic3250 {
        require(w3250 > 1 && h3250 > 1 && observedBinary3250.size == w3250 * h3250)
        require(veto3250 == null || veto3250.size == observedBinary3250.size)
        val center3250 = Point3250(
            (pupilOd3250.x3250 + pupilOi3250.x3250) * .5f,
            (pupilOd3250.y3250 + pupilOi3250.y3250) * .5f
        )
        val tol3250 = max(1f, toleranceMm3250 * ppm3250)
        val rows3250 = ArrayList<DiagnosticRay3250>(RAYS3250 * 4)
        val csv3250 = StringBuilder("eye,stage,ray,angleDeg,sector,expectedPx,firstPx,nearestPx,residualSignedPx,weight,withinTolerance,continuous,firstCongruent,firstState,candidatesPx\n")
        fun record3250(
            eye3250: String, stage3250: String, pupil3250: Point3250,
            source3250: List<Point3250?>, pose3250: Pose3250,
            continuous3250: BooleanArray, observed3250: Array<FloatArray>
        ) {
            val expected3250 = projectedRadii3250(
                projected3250(source3250, pose3250, center3250), pupil3250
            )
            val firstRadii3250 = FloatArray(RAYS3250) { j3250 ->
                observed3250[j3250].firstOrNull() ?: Float.NaN
            }
            val congruence3250 = PrecalRadialCongruence3250.classify3250(
                firstRadii3250, max(2.7f, ppm3250), minRun3250 = 3
            )
            for (i3250 in 0 until RAYS3250) {
                val co3250 = COS3250[i3250]
                val si3250 = SIN3250[i3250]
                val sector3250 = if (si3250 > .20f) "BOTTOM" else if (si3250 < -.25f) "TOP"
                    else if ((eye3250 == "OD" && co3250 > 0f) ||
                        (eye3250 == "OI" && co3250 < 0f)) "NASAL" else "TEMPORAL"
                val weight3250 = if (si3250 > .20f) 1.6f else if (si3250 < -.25f) .20f else 1f
                val expected=expected3250[i3250]
                val hits=observed3250[i3250]
                val nearest=if (expected.isFinite() && hits.isNotEmpty())
                    hits.minByOrNull { abs(it-expected) } ?: Float.NaN else Float.NaN
                val first=hits.firstOrNull() ?: Float.NaN
                val residual=if (nearest.isFinite() && expected.isFinite()) nearest-expected else Float.NaN
                val within=residual.isFinite() && abs(residual)<=tol3250
                val continuous=continuous3250.getOrElse(i3250){false}
                rows3250.add(DiagnosticRay3250(eye3250,stage3250,i3250,sector3250,
                    expected,hits.copyOf(),nearest,first,residual,weight3250,within,continuous,
                    congruence3250.states3250[i3250] == PrecalRadialCongruence3250.State3250.CONGRUENT,
                    congruence3250.states3250[i3250].name))
                fun fmt(v:Float)=if(v.isFinite()) v.toString() else ""
                csv3250.append(listOf(eye3250,stage3250,i3250.toString(),
                    (i3250 * 360.0/RAYS3250).toString(),sector3250,fmt(expected),
                    fmt(first),fmt(nearest),fmt(residual),weight3250.toString(),
                    within.toString(),continuous.toString(),
                    (congruence3250.states3250[i3250] == PrecalRadialCongruence3250.State3250.CONGRUENT).toString(),
                    congruence3250.states3250[i3250].name,
                    hits.joinToString("|")).joinToString(",")).append('\n')
            }
        }
        for ((eye,pupil,source,oldProfile,newProfile) in listOf(
            EyeTuple3250("OD",pupilOd3250,sourceOdProjected3250,
                winner3250.initial3250.od3250,winner3250.best3250.od3250),
            EyeTuple3250("OI",pupilOi3250,sourceOiProjected3250,
                winner3250.initial3250.oi3250,winner3250.best3250.oi3250)
        )) {
            val observations=faceRadii3250(observedBinary3250,veto3250,w3250,h3250,pupil,ppm3250)
            record3250(eye,"ZERO",pupil,source,Pose3250(),oldProfile.continuous3250,observations)
            record3250(eye,"BEST",pupil,source,winner3250.pose3250,newProfile.continuous3250,observations)
        }
        val summary=buildString {
            appendLine("PRECAL_FROZEN_DIAGNOSTIC3250 tolerancePx=$tol3250")
            for(group in rows3250.groupBy { Triple(it.eye3250,it.stage3250,it.sector3250) }) {
                val items=group.value
                val valid=items.mapNotNull { it.residual3250.takeIf(Float::isFinite) }
                val sorted=valid.sorted()
                val median=if(sorted.isNotEmpty()) sorted[sorted.size/2] else Float.NaN
                val mae=if(valid.isNotEmpty()) valid.map{abs(it)}.average() else Double.NaN
                appendLine("${group.key} rays=${items.size} within=${items.count{it.within3250}} continuous=${items.count{it.continuous3250}} firstCongruent=${items.count{it.firstCongruent3250}} firstJump=${items.count{it.firstState3250 == "RADIAL_JUMP"}} signedMedian=$median mae=$mae")
            }
            fun terms(p:Probe3250):String {
                val od=p.od3250;val oi=p.oi3250
                return "worst=${.55f*min(od.coverage3250,oi.coverage3250)} avg=${.20f*(od.coverage3250+oi.coverage3250)/2f} bottom=${.25f*min(od.bottomCoverage3250,oi.bottomCoverage3250)} total=${p.balancedScore3250}"
            }
            appendLine("ZERO_SCORE ${terms(winner3250.initial3250)}")
            appendLine("BEST_SCORE ${terms(winner3250.best3250)}")
        }
        return Diagnostic3250(rows3250,summary,csv3250.toString())
    }

    private data class EyeTuple3250(
        val eye:String,val pupil:Point3250,val source:List<Point3250?>,
        val before:EyeProfile3250,val after:EyeProfile3250
    )

    /** One SE(2) pose for both eyes; also used by the Z-anchored full mask. */
    fun projectPoint3250(
        p3250: Point3250, pose3250: Pose3250, center3250: Point3250
    ): Point3250 {
        val a3250 = pose3250.rotation3250 * PI / 180.0
        val co3250 = cos(a3250).toFloat()
        val si3250 = sin(a3250).toFloat()
        val dx3250 = p3250.x3250 - center3250.x3250
        val dy3250 = p3250.y3250 - center3250.y3250
        return Point3250(
            center3250.x3250 + co3250 * dx3250 - si3250 * dy3250 + pose3250.tx3250,
            center3250.y3250 + si3250 * dx3250 + co3250 * dy3250 + pose3250.ty3250
        )
    }

    /** Rotacion computada UNA sola vez por pose, no 1600 veces. */
    fun projected3250(
        points3250: List<Point3250?>,
        pose3250: Pose3250,
        center3250: Point3250
    ): List<Point3250?> {
        val a3250 = pose3250.rotation3250 * PI / 180.0
        val co3250 = cos(a3250).toFloat()
        val si3250 = sin(a3250).toFloat()
        return points3250.map { p3250 ->
            if (p3250 == null) null else {
                val dx3250 = p3250.x3250 - center3250.x3250
                val dy3250 = p3250.y3250 - center3250.y3250
                Point3250(
                    center3250.x3250 + co3250 * dx3250 - si3250 * dy3250 + pose3250.tx3250,
                    center3250.y3250 + si3250 * dx3250 + co3250 * dy3250 + pose3250.ty3250
                )
            }
        }
    }

    /**
     * Reproyeccion exacta por INTERSECCION de segmentos del contorno fuente.
     * Un null rompe la continuidad; nunca se unen puntos a traves de un hueco.
     */
    private fun projectedRadii3250(
        projected3250: List<Point3250?>,
        pupil3250: Point3250
    ): FloatArray {
        val radii3250 = FloatArray(RAYS3250) { Float.NaN }
        if (projected3250.size < 8) return radii3250
        for (i3250 in projected3250.indices) {
            val a3250 = projected3250[i3250] ?: continue
            val b3250 = projected3250[(i3250 + 1) % projected3250.size] ?: continue
            val ax3250 = a3250.x3250 - pupil3250.x3250
            val ay3250 = a3250.y3250 - pupil3250.y3250
            val sx3250 = b3250.x3250 - a3250.x3250
            val sy3250 = b3250.y3250 - a3250.y3250
            val a0 = atan2(ay3250.toDouble(), ax3250.toDouble())
            var da = atan2(
                b3250.y3250 - pupil3250.y3250,
                b3250.x3250 - pupil3250.x3250
            ) - a0
            while (da > PI) da -= 2 * PI
            while (da < -PI) da += 2 * PI
            // Una discontinuidad grande no es un segmento local confiable.
            if (abs(da) > 0.22) continue
            val lo = ceil(min(a0, a0 + da) / STEP3250 - 1e-6).toInt()
            val hi = floor(max(a0, a0 + da) / STEP3250 + 1e-6).toInt()
            if (hi - lo > 10) continue
            for (k3250 in lo..hi) {
                val j3250 = (k3250 % RAYS3250 + RAYS3250) % RAYS3250
                val co3250 = COS3250[j3250]
                val si3250 = SIN3250[j3250]
                val den3250 = co3250 * sy3250 - si3250 * sx3250
                if (abs(den3250) < 1e-5f) continue
                val radius3250 = (ax3250 * sy3250 - ay3250 * sx3250) / den3250
                val u3250 = (ax3250 * si3250 - ay3250 * co3250) / den3250
                if (radius3250 <= 0f || u3250 < -0.002f || u3250 > 1.002f) continue
                val previous3250 = radii3250[j3250]
                if (!previous3250.isFinite() || radius3250 < previous3250) {
                    radii3250[j3250] = radius3250
                }
            }
        }
        return radii3250
    }

    /** Hits del BINARIO ORIGINAL por cada rayo pupilar; ninguna poli ni Precal agregado. */
    private fun faceRadii3250(
        binary3250: ByteArray,
        veto3250: ByteArray?,
        w3250: Int,
        h3250: Int,
        pupil3250: Point3250,
        ppm3250: Float
    ): Array<FloatArray> {
        val maxR3250 = min(hypot(w3250.toFloat(), h3250.toFloat()), 45f * ppm3250)
        // Zona central estrictamente excluida: no buscar iris, pupila ni parpados.
        // El aro proyectado sigue siendo la referencia para la coincidencia radial.
        val minR3250 = max(5f, 10f * ppm3250)
        fun occupied3250(x3250: Int, y3250: Int): Boolean {
            // HARD primero sobre la vecindad completa, sin depender
            // del orden de exploracion de los nueve pixeles.
            if (veto3250 != null) {
                for (dy3250 in -1..1) for (dx3250 in -1..1) {
                    val xx3250 = x3250 + dx3250
                    val yy3250 = y3250 + dy3250
                    if (xx3250 in 0 until w3250 && yy3250 in 0 until h3250 &&
                        veto3250[yy3250 * w3250 + xx3250].toInt() != 0) return false
                }
            }
            for (dy3250 in -1..1) for (dx3250 in -1..1) {
                val xx3250 = x3250 + dx3250
                val yy3250 = y3250 + dy3250
                if (xx3250 in 0 until w3250 && yy3250 in 0 until h3250 &&
                    binary3250[yy3250 * w3250 + xx3250].toInt() != 0) return true
            }
            return false
        }
        return Array(RAYS3250) { ray3250 ->
            val result3250 = ArrayList<Float>(16)
            val co3250 = COS3250[ray3250]
            val si3250 = SIN3250[ray3250]
            var on3250 = false
            var sum3250 = 0f
            var count3250 = 0
            var lastOn3250 = Float.NaN
            fun commit3250() {
                if (count3250 > 0) result3250 += sum3250 / count3250
                on3250 = false
                sum3250 = 0f
                count3250 = 0
            }
            var r3250 = minR3250
            while (r3250 <= maxR3250 && result3250.size < 16) {
                val x3250 = (pupil3250.x3250 + r3250 * co3250).roundToInt()
                val y3250 = (pupil3250.y3250 + r3250 * si3250).roundToInt()
                if (x3250 !in 0 until w3250 || y3250 !in 0 until h3250) break
                val present3250 = occupied3250(x3250, y3250)
                if (present3250) {
                    if (on3250 && r3250 - lastOn3250 > 2.1f) commit3250()
                    on3250 = true
                    sum3250 += r3250
                    count3250++
                    lastOn3250 = r3250
                } else if (on3250 && r3250 - lastOn3250 > 2.1f) {
                    commit3250()
                }
                r3250 += 0.85f
            }
            if (on3250) commit3250()
            result3250.toFloatArray()
        }
    }

    private fun emptyEye3250(): EyeProfile3250 = EyeProfile3250(
        0f, 0f, 0f, 0, 0, 0, Float.NaN,
        FloatArray(RAYS3250) { Float.NaN },
        FloatArray(RAYS3250) { Float.NaN },
        BooleanArray(RAYS3250)
    )

    private fun evalEye3250(
        source3250: List<Point3250?>,
        pose3250: Pose3250,
        center3250: Point3250,
        pupil3250: Point3250,
        observed3250: Array<FloatArray>,
        ppm3250: Float,
        matchHalfWidthMm3250: Float
    ): EyeProfile3250 {
        val expected3250 = projectedRadii3250(
            projected3250(source3250, pose3250, center3250), pupil3250
        )
        // Preserve both first and second observed edges. Select a continuous
        // wall in FIL-relative radius, never a nearest-hit rescue per ray.
        // A gap is legal; false evidence is not. Post-gate runs are mandatory.
        val found3250 = FloatArray(RAYS3250) { Float.NaN }
        val hits3250 = BooleanArray(RAYS3250)
        val tol3250 = max(1f, matchHalfWidthMm3250 * ppm3250)
        val continuityTol3250 = max(2.7f, .7f * ppm3250)
        var validWeight3250 = 0f
        var validBottom3250 = 0f
        var validTop3250 = 0f
        var sumError3250 = 0f
        var nErr3250 = 0
        fun weight3250(j3250: Int): Float = when {
            SIN3250[j3250] > .20f -> 1.6f
            SIN3250[j3250] < -.25f -> .20f
            else -> 1f
        }
        val candidates3250 = Array(RAYS3250) { j3250 ->
            val r3250 = expected3250[j3250]
            if (!r3250.isFinite()) floatArrayOf()
            else observed3250[j3250].take(2).filter { it.isFinite() &&
                abs(it-r3250)<=tol3250 }.toFloatArray()
        }
        // DP chooses an entire sequence (with an explicit missing state).
        // Transition costs are on residuals, not raw radius, so FIL curvature
        // is preserved. A large jump can only be resolved as missing evidence.
        val costs3250 = Array(RAYS3250) { j3250 ->
            FloatArray(candidates3250[j3250].size+1) { Float.POSITIVE_INFINITY }
        }
        val parents3250 = Array(RAYS3250) { j3250 ->
            IntArray(candidates3250[j3250].size+1) { -1 }
        }
        fun local3250(j3250:Int,k3250:Int):Float =
            if (k3250==candidates3250[j3250].size) 2.5f
            else abs(candidates3250[j3250][k3250]-expected3250[j3250])+
                k3250*.15f
        for(k3250 in costs3250[0].indices)
            costs3250[0][k3250]=local3250(0,k3250)
        for(j3250 in 1 until RAYS3250) {
            for(k3250 in costs3250[j3250].indices) {
                val current3250=candidates3250[j3250].getOrNull(k3250)
                for(prev3250 in costs3250[j3250-1].indices) {
                    val prior3250=candidates3250[j3250-1].getOrNull(prev3250)
                    val transition3250=when {
                        current3250==null && prior3250==null -> 0f
                        current3250==null || prior3250==null -> 1.5f
                        else -> {
                            val residualJump3250=abs(
                                (current3250-expected3250[j3250])-
                                (prior3250-expected3250[j3250-1]))
                            if(residualJump3250>continuityTol3250)
                                Float.POSITIVE_INFINITY
                            else residualJump3250*.5f
                        }
                    }
                    val total3250=costs3250[j3250-1][prev3250]+
                        transition3250+local3250(j3250,k3250)
                    if(total3250<costs3250[j3250][k3250]) {
                        costs3250[j3250][k3250]=total3250
                        parents3250[j3250][k3250]=prev3250
                    }
                }
            }
        }
        var state3250=costs3250.last().indices.minByOrNull {
            costs3250.last()[it]
        } ?: costs3250.last().lastIndex
        for(j3250 in RAYS3250-1 downTo 0) {
            val selected3250=candidates3250[j3250].getOrNull(state3250)
            if(selected3250!=null) {
                found3250[j3250]=selected3250
                hits3250[j3250]=true
            }
            if(j3250>0)state3250=parents3250[j3250][state3250]
                .coerceAtLeast(0)
        }
        for (j3250 in 0 until RAYS3250) {
            val r3250=expected3250[j3250]
            if (!r3250.isFinite()) continue
            val w3250=weight3250(j3250)
            validWeight3250+=w3250
            if (SIN3250[j3250] > .20f) validBottom3250+=w3250
            if (SIN3250[j3250] < -.25f) validTop3250+=w3250
        }
        // Count errors only after validating the contiguous runs below.
        // FIL defines the expected tangent and curvature in radial coordinates.
        // RGB only verifies that the selected hits reproduce that progression.
        // Evaluate triplets, including a switch from first to second hit.
        // Never interpolate a missing hit or change FIL geometry.
        val shapeRejected3250=BooleanArray(RAYS3250)
        val curvatureTolerance3250=max(2.7f,.7f*ppm3250)
        for(j3250 in 1 until RAYS3250-1) {
            if(!hits3250[j3250-1]||!hits3250[j3250]||!hits3250[j3250+1])continue
            val left3250=found3250[j3250-1]-expected3250[j3250-1]
            val middle3250=found3250[j3250]-expected3250[j3250]
            val right3250=found3250[j3250+1]-expected3250[j3250+1]
            val tangentMismatch3250=max(abs(middle3250-left3250),
                abs(right3250-middle3250))
            val curvatureMismatch3250=abs(left3250-2f*middle3250+right3250)
            if(tangentMismatch3250>curvatureTolerance3250 ||
                curvatureMismatch3250>2f*curvatureTolerance3250)
                shapeRejected3250[j3250]=true
        }
        for(j3250 in shapeRejected3250.indices)if(shapeRejected3250[j3250])
            hits3250[j3250]=false
        // Evidencia util = series radiales consecutivas, no coincidencias aisladas.
        val good3250 = BooleanArray(RAYS3250)
        var runs3250 = 0
        var bottomRuns3250 = 0
        // La duplicacion de la vuelta maneja correctamente tramos cruzando el indice 0.
        val firstGap3250 = (0 until RAYS3250).firstOrNull { !hits3250[it] }
        val begin3250 = if (firstGap3250 == null) 0 else (firstGap3250 + 1) % RAYS3250
        var run3250 = ArrayList<Int>()
        fun flush3250() {
            if (run3250.size >= MIN_RUN3250) {
                runs3250++
                if (run3250.any { SIN3250[it] > .20f }) bottomRuns3250++
                for (j3250 in run3250) good3250[j3250] = true
            }
            run3250 = ArrayList()
        }
        for (step3250 in 0 until RAYS3250) {
            val j3250 = (begin3250 + step3250) % RAYS3250
            if (!hits3250[j3250]) {
                flush3250()
                continue
            }
            val last3250 = run3250.lastOrNull()
            if (last3250 != null) {
                val jump3250 = abs(found3250[j3250] - found3250[last3250])
                val expectedJump3250 = abs(expected3250[j3250] - expected3250[last3250])
                if (jump3250 > expectedJump3250 + max(2.7f, .7f * ppm3250)) flush3250()
            }
            run3250 += j3250
        }
        flush3250()
        var support3250 = 0f
        var supportBottom3250 = 0f
        var supportTop3250 = 0f
        var matched3250 = 0
        for (j3250 in 0 until RAYS3250) {
            if (!good3250[j3250]) continue
            matched3250++
            sumError3250 += abs(found3250[j3250]-expected3250[j3250])
            nErr3250++
            val w3250 = weight3250(j3250)
            support3250 += w3250
            if (SIN3250[j3250] > .20f) supportBottom3250 += w3250
            if (SIN3250[j3250] < -.25f) supportTop3250 += w3250
        }
        return EyeProfile3250(
            if (validWeight3250 > 0f) support3250 / validWeight3250 else 0f,
            if (validBottom3250 > 0f) supportBottom3250 / validBottom3250 else 0f,
            if (validTop3250 > 0f) supportTop3250 / validTop3250 else 0f,
            matched3250, runs3250, bottomRuns3250,
            if (nErr3250 > 0) sumError3250 / nErr3250 else Float.NaN,
            expected3250, found3250, good3250
        )
    }

    fun audit3250(
        observedBinary3250: ByteArray,
        veto3250: ByteArray?,
        w3250: Int,
        h3250: Int,
        pupilOd3250: Point3250,
        pupilOi3250: Point3250,
        sourceOdProjected3250: List<Point3250?>,
        sourceOiProjected3250: List<Point3250?>,
        ppm3250: Float,
        matchHalfWidthMm3250: Float = .74f,
        // Keep facial radial sampling identical across scale hypotheses.
        observedScanPpm3250: Float = ppm3250,
        // Optional bridge/midline constraint: X is derived from candidate Y and roll, never optimized freely.
        txForPose3250: ((Float, Float) -> Float)? = null
    ): Result3250 {
        require(w3250 > 1 && h3250 > 1 && observedBinary3250.size == w3250 * h3250)
        require(veto3250 == null || veto3250.size == observedBinary3250.size)
        require(ppm3250.isFinite() && ppm3250 > 0f)
        require(observedScanPpm3250.isFinite() && observedScanPpm3250 > 0f)
        require(matchHalfWidthMm3250.isFinite() && matchHalfWidthMm3250 > 0f)
        require(sourceOdProjected3250.size == 800 && sourceOiProjected3250.size == 800)
        val center3250 = Point3250(
            (pupilOd3250.x3250 + pupilOi3250.x3250) * .5f,
            (pupilOd3250.y3250 + pupilOi3250.y3250) * .5f
        )
        val odObserved3250 = faceRadii3250(observedBinary3250, veto3250,
            w3250, h3250, pupilOd3250, observedScanPpm3250)
        val oiObserved3250 = faceRadii3250(observedBinary3250, veto3250,
            w3250, h3250, pupilOi3250, observedScanPpm3250)

        // Tight metric guide needs a coarse basin search first; otherwise
        // 2mm coarse steps can skip a 0.3mm band entirely. The FINAL score,
        // acceptance and reported pose always use the exact 0.3mm guide.
        var activeHalfMm3250=max(matchHalfWidthMm3250,.74f)
        fun eval3250(p3250: Pose3250): Probe3250 {
            val od3250 = evalEye3250(sourceOdProjected3250, p3250,
                center3250, pupilOd3250, odObserved3250, ppm3250, activeHalfMm3250)
            val oi3250 = evalEye3250(sourceOiProjected3250, p3250,
                center3250, pupilOi3250, oiObserved3250, ppm3250, activeHalfMm3250)
            // La peor cobertura de los dos ojos manda; no se compensa OD con OI.
            val balanced3250 = min(od3250.coverage3250, oi3250.coverage3250)
            val average3250 = (od3250.coverage3250 + oi3250.coverage3250) * .5f
            val bottom3250 = min(od3250.bottomCoverage3250, oi3250.bottomCoverage3250)
            val score3250 = .55f * balanced3250 + .20f * average3250 +
                .25f * bottom3250
            return Probe3250(od3250, oi3250, score3250)
        }

        val initial3250 = eval3250(Pose3250())
        var bestPose3250 = Pose3250()
        var best3250 = initial3250
        var considered3250 = 1
        fun consider3250(candidate3250: Pose3250) {
            val p3250=if(txForPose3250==null) candidate3250 else candidate3250.copy(
                tx3250=txForPose3250(candidate3250.ty3250,candidate3250.rotation3250))
            if(!p3250.tx3250.isFinite())return
            if (abs(p3250.rotation3250) > 5f ||
                abs(p3250.tx3250) > 5f * ppm3250 ||
                abs(p3250.ty3250) > 10f * ppm3250) return
            val score3250 = eval3250(p3250)
            considered3250++
            val movement3250 = abs(p3250.tx3250) + abs(p3250.ty3250) +
                abs(p3250.rotation3250) * ppm3250
            val bestMovement3250 = abs(bestPose3250.tx3250) + abs(bestPose3250.ty3250) +
                abs(bestPose3250.rotation3250) * ppm3250
            if (score3250.balancedScore3250 > best3250.balancedScore3250 + 1e-5f ||
                (abs(score3250.balancedScore3250 - best3250.balancedScore3250) <= 1e-5f &&
                    movement3250 < bestMovement3250)) {
                bestPose3250 = p3250
                best3250 = score3250
            }
        }

        // Barrido grueso en mm de imagen, no en radio de la cruz.
        for (roll3250 in -5..5 step 2)
            for (dyMm3250 in -10..10 step 2)
                for (dxMm3250 in (if(txForPose3250==null) -4..4 step 2 else 0..0))
                    consider3250(Pose3250(dxMm3250 * ppm3250,
                        dyMm3250 * ppm3250, roll3250.toFloat()))

        val coarse3250 = bestPose3250
        // Refinamiento local: sigue siendo una sola pose rigida OD+OI.
        for (a3250 in -3..3)
            for (y3250 in -4..4)
                for (x3250 in (if(txForPose3250==null) -3..3 else 0..0))
                    consider3250(Pose3250(
                        coarse3250.tx3250 + .5f * x3250 * ppm3250,
                        coarse3250.ty3250 + .5f * y3250 * ppm3250,
                        coarse3250.rotation3250 + .5f * a3250
                    ))

        // Freeze the broad solution as a starting pose, then fit ONLY
        // against the 0.3mm guide with 0.25mm/0.25deg steps.
        val finalInitial3250: Probe3250
        if (matchHalfWidthMm3250 < .74f) {
            activeHalfMm3250=matchHalfWidthMm3250
            finalInitial3250=eval3250(Pose3250())
            best3250=eval3250(bestPose3250)
            val broadPose3250=bestPose3250
            for (a3250 in -5..5) for (y3250 in -5..5) for (x3250 in (if(txForPose3250==null) -5..5 else 0..0)) {
                consider3250(Pose3250(
                    broadPose3250.tx3250 + .25f*x3250*ppm3250,
                    broadPose3250.ty3250 + .25f*y3250*ppm3250,
                    broadPose3250.rotation3250 + .25f*a3250
                ))
            }
        } else {
            finalInitial3250=initial3250
        }

        val boundary3250 = abs(bestPose3250.rotation3250) >= 4.75f ||
            abs(bestPose3250.tx3250) >= 4.75f * ppm3250 ||
            abs(bestPose3250.ty3250) >= 9.5f * ppm3250
        val accepted3250 = !boundary3250 &&
            best3250.od3250.coverage3250 >= .15f &&
            best3250.oi3250.coverage3250 >= .15f &&
            best3250.od3250.bottomCoverage3250 >= .10f &&
            best3250.oi3250.bottomCoverage3250 >= .10f &&
            best3250.od3250.bottomRuns3250 >= 1 &&
            best3250.oi3250.bottomRuns3250 >= 1 &&
            (best3250.balancedScore3250 >= finalInitial3250.balancedScore3250 + .04f ||
                (finalInitial3250.balancedScore3250 >= .40f &&
                    best3250.balancedScore3250 >= finalInitial3250.balancedScore3250 - .01f))
        val rawPixels3250 = observedBinary3250.count { it.toInt() != 0 }
        val excludedPixels3250 = if (veto3250 == null) 0 else
            observedBinary3250.indices.count { j3250 ->
                observedBinary3250[j3250].toInt() != 0 && veto3250[j3250].toInt() != 0
            }
        return Result3250(finalInitial3250, best3250, bestPose3250,
            considered3250, accepted3250, boundary3250, excludedPixels3250,
            rawPixels3250)
    }
}

