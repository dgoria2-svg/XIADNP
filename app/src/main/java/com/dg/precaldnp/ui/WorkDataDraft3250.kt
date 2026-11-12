package com.dg.precaldnp.ui

enum class JobType3250 {
    LENSES_ONLY,
    WITH_FRAME
}

enum class VisionType3250 {
    SINGLE_VISION,
    BIFOCAL,
    MULTIFOCAL,
    OCCUPATIONAL
}

enum class FrameType3250 {
    FULL_RIM,
    GROOVED,
    DRILLED,
    SAFETY
}

data class WorkDataDraft3250(
    val laboratoryName3250: String = "",
    val customerCode3250: String = "0",
    val jobType3250: JobType3250 = JobType3250.LENSES_ONLY,
    val visionType3250: VisionType3250 = VisionType3250.SINGLE_VISION,
    val frameType3250: FrameType3250 = FrameType3250.FULL_RIM,
    /** Puente del armazón en mm (DBL en el OMA). Obligatorio para compartir. */
    val bridgeMm3250: Double? = null,
    val odSphere3250: Double? = null,
    val odCylinder3250: Double? = null,
    val odAxis3250: Int? = null,
    val odPrism3250: Double? = null,
    val odBaseDeg3250: Int? = null,
    val odAddDeg3250: Double? = null,
    val odIpdMm3250: Double? = null,
    val odSegHeightMm3250: Double? = null,
    val odOchtMm3250: Double? = null,
    val oiSphere3250: Double? = null,
    val oiCylinder3250: Double? = null,
    val oiAxis3250: Int? = null,
    val oiPrism3250: Double? = null,
    val oiBaseDeg3250: Int? = null,
    val oiAddDeg3250: Double? = null,
    val oiIpdMm3250: Double? = null,
    val oiSegHeightMm3250: Double? = null,
    val oiOchtMm3250: Double? = null,
    val lensDescription3250: String = ""
) {
    companion object {
        val jobTypes3250 = JobType3250.entries.toList()
        val visionTypes3250 = VisionType3250.entries.toList()
        val frameTypes3250 = FrameType3250.entries.toList()

        fun parseLegacyJobType3250(raw3250: String?): JobType3250 = when (raw3250) {
            JobType3250.WITH_FRAME.name, "Con armazón" -> JobType3250.WITH_FRAME
            else -> JobType3250.LENSES_ONLY
        }

        fun parseLegacyVisionType3250(raw3250: String?): VisionType3250 = when (raw3250) {
            VisionType3250.BIFOCAL.name, "Bifocal" -> VisionType3250.BIFOCAL
            VisionType3250.MULTIFOCAL.name, "Multifocal" -> VisionType3250.MULTIFOCAL
            VisionType3250.OCCUPATIONAL.name, "Ocupacional" -> VisionType3250.OCCUPATIONAL
            else -> VisionType3250.SINGLE_VISION
        }

        fun parseLegacyFrameType3250(raw3250: String?): FrameType3250 = when (raw3250) {
            FrameType3250.GROOVED.name, "Ranurado" -> FrameType3250.GROOVED
            FrameType3250.DRILLED.name, "Perforado" -> FrameType3250.DRILLED
            FrameType3250.SAFETY.name, "Seguridad" -> FrameType3250.SAFETY
            else -> FrameType3250.FULL_RIM
        }
    }
}
