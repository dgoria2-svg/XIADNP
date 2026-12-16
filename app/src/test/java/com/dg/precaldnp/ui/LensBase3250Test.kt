package com.dg.precaldnp.ui

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
class LensBase3250Test {
    private fun decision(value: Double, click: Int? = null) =
        LensBase3250.resolve("s", JSONObject().put("token","s").put("measuredBase",value), click)

    @Test fun preselectionIsNotQuantization() {
        for ((value, profile) in listOf(3.0 to 4, 3.72 to 4, 6.0 to 4, 6.01 to 8)) {
            val c = decision(value)
            assertEquals(profile, c.selected)
            assertEquals(value, c.used!!, 0.0)
            assertEquals(value, c.preview!!, 0.0)
            val manual = decision(value, 12-profile)
            assertEquals(12-profile, manual.selected)
            assertEquals((12-profile).toDouble(), manual.preview!!, 0.0)
            assertEquals(value, manual.used!!, 0.0)
            assertEquals("MEASURED", manual.write(JSONObject()).getString("baseSource"))
        }
        val flat = decision(2.99, 8)
        assertTrue(flat.locked)
        assertNull(flat.selected)
        assertEquals(2.99, flat.preview!!, 0.0)
        assertEquals(2.99, flat.used!!, 0.0)
    }

    @Test fun missingOrUnrelatedCaptureRequiresExplicitChoice() {
        val other = JSONObject().put("token","old").put("measuredBase",5.2)
        assertNull(LensBase3250.resolve("new",other).used)
        assertNull(LensBase3250.resolve(null,null,5).used)
        assertNull(decision(0.0).used)
        for (choice in listOf(4,8)) {
            val c = LensBase3250.resolve("new",other,choice)
            assertEquals(choice.toDouble(), c.used!!, 0.0)
            assertEquals("USER_SELECTED", c.write(JSONObject()).getString("baseSource"))
        }
    }

    private fun ellipse(base: Double, split: Double = base, registered: Boolean = false): JSONObject {
        val xs = DoubleArray(800) { 26*cos(it*PI/400) }
        val ys = DoubleArray(800) { 18*sin(it*PI/400) }
        val points = xs.indices.map { i ->
            fun z(b: Double): Double {
                val r = 530/b
                return 8 - r + sqrt(r*r-xs[i]*xs[i]-ys[i]*ys[i])
            }
            SweepLensFit3250.Edge(i,xs[i],ys[i],z(base),0.2,z(base),z(split))
        }
        return SweepLensFit3250.evaluate(points,xs,ys,registeredProfiles=registered)
    }

    private fun evidence(fit: JSONObject, complete: Boolean=true): JSONObject {
        val grid = JSONObject().put("status","INSUFFICIENT_REGISTERED_VIEWS").put("freeEdgeFit",fit)
        val m = JSONObject().put("illuminationCompleted",complete)
            .put("evidenceReconstruction",JSONObject().put("demolens_grid",grid))
        return JSONObject(FacePoseReview3250.precal("s",m).json)
    }

    @Test fun independentCurvaturesAreRecoveredWithoutABaseFourPrior() {
        for (base in listOf(2.6, 4.71, 7.24)) {
            val fit = ellipse(base)
            assertEquals(SweepLensFit3250.READY,fit.getString("status"))
            val result = evidence(fit)
            assertEquals(base,result.getDouble("base"),1e-6)
            assertTrue(result.getBoolean("baseMeasured"))
            assertEquals(base>=3,result.getBoolean("selectorEnabled"))
            assertTrue(evidence(fit,false).isNull("base"))
        }
    }

    @Test fun zipUsesTheSweepWhenItArrivesAfterTheFaceCapture() {
        var available = false
        val pending = FaceCRecord3250("""{"status":"PENDING_SWEEP"}""") {
            check(available)
            FaceCRecord3250(decision(5.27,8).write(JSONObject()).toString())
        }
        available = true
        val bytes = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bytes).use {
            FacePoseReview3250.append(it,JSONObject(),"FACE",pending)
        }
        java.util.zip.ZipInputStream(bytes.toByteArray().inputStream()).use {
            assertEquals("diagnostics/face_c.json",it.nextEntry.name)
            val report = JSONObject(it.readBytes().decodeToString())
            assertEquals(5.27,report.getDouble("base"),0.0)
            assertEquals(8,report.getInt("selectorBase"))
        }
    }

    @Test fun measuredProfileSurvivesSerializationAndManualChanges() {
        val value = 5.276
        val grid = JSONObject().put("registeredGlobalFit",ellipse(value,registered=true))
        val m = JSONObject().put("illuminationCompleted",true)
            .put("evidenceReconstruction",JSONObject().put("demolens_grid",grid))
        val payload = LensBase3250.evidence("s",m).toString()
        val c = LensBase3250.resolve("s",JSONObject(payload),8)
        assertEquals(value,c.used!!,1e-6)
        assertEquals(8.0,c.preview!!,0.0)
        assertEquals(4,LensBase3250.profile(c.measured))
        assertNull(LensBase3250.resolve("other",JSONObject(payload)).used)
    }

    @Test fun freeOutlineIsInvariantToIndexOriginAndDirection() {
        val xs = DoubleArray(800) { 26*cos(it*PI/400)+1.5*sin(it*PI/200) }
        val ys = DoubleArray(800) { 18*sin(it*PI/400) }
        val points = xs.indices.filter { it !in 146..304 && it !in 527..669 }.map { i ->
            val r = 530.0/4.002
            val z = 5-r+sqrt(r*r-xs[i]*xs[i]-ys[i]*ys[i])+0.1*sin(i*PI/50)
            SweepLensFit3250.Edge(i,xs[i],ys[i],z,0.4,z,z)
        }
        fun replay(offset: Int, sign: Int): Double {
            fun source(i:Int) = (sign*(i-offset)+1600)%800
            val ordered = points.map{it.copy(index=(offset+sign*it.index+800)%800)}.sortedBy{it.index}
            val result = SweepLensFit3250.evaluate(ordered,DoubleArray(800){xs[source(it)]},
                DoubleArray(800){ys[source(it)]})
            assertEquals(SweepLensFit3250.READY,result.getString("status"))
            assertFalse(result.has("holdoutRmsMm"))
            return result.getDouble("candidateBase")
        }
        val original = replay(0,1)
        for (offset in listOf(10,25,50,218)) for (sign in listOf(-1,1))
            assertEquals(original,replay(offset,sign),1e-8)
        val half = points.filter { it.x > 0 }
        assertNotEquals(SweepLensFit3250.READY,
            SweepLensFit3250.evaluate(half,xs,ys).getString("status"))
    }

    @Test fun fullEdgeIsUsedWhenBothFitsPass() {
        val grid = JSONObject().put("registeredGlobalFit",ellipse(5.0,registered=true))
            .put("freeEdgeFit",ellipse(4.002))
        val m = JSONObject().put("illuminationCompleted",true)
            .put("evidenceReconstruction",JSONObject().put("demolens_grid",grid))
        val c = LensBase3250.resolve("s",LensBase3250.evidence("s",m))
        assertEquals(4,c.selected)
        assertEquals(4.002,c.used!!,1e-6)
    }

    @Test fun contradictoryViewsCannotPreselect() {
        val fit = ellipse(3.58,2.23)
        assertEquals("VIEW_SPLIT_DISAGREEMENT",fit.getString("status"))
        val report = evidence(fit)
        assertEquals("AWAITING_SELECTION",report.getString("baseSource"))
        assertTrue(report.isNull("base"))
        assertTrue(report.isNull("preselectedBase"))
        assertTrue(report.getBoolean("selectorEnabled"))
    }
    @Test fun triangulateTwentyIndependentViews() {
        for(base in listOf(2.75,4.8,7.6)){
            val radius=530/base
            val xs=DoubleArray(800){26*cos(it*PI/400)}
            val ys=DoubleArray(800){18*sin(it*PI/400)}
            val views=List(20) { i ->
                val cx=45*cos(i*PI/10)
                val cy=45*sin(i*PI/10)
                fun coord(p:DoubleArray,c:Double)=DoubleArray(800) { k ->
                    val z=7-radius+sqrt(radius*radius-xs[k]*xs[k]-ys[k]*ys[k])
                    (300*p[k]-c*z)/(300-z)
                }
                SweepLensFit3250.View(i,cx,cy,300.0,coord(xs,cx),coord(ys,cy))
            }
            val fit=SweepLensFit3250.fit(views)
            assertTrue(fit.getBoolean("baseMeasured"))
            assertEquals(base,fit.getDouble("candidateBase"),0.02)
            assertFalse(SweepLensFit3250.fit(views.take(9)).getBoolean("baseMeasured"))
        }
    }
}
