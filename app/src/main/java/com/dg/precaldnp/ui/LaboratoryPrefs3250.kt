package com.dg.precaldnp.ui

import android.content.Context

object LaboratoryPrefs3250 {

    private const val PREFS3250 = "precal_v6_work_prefs_3250"
    private const val KEY_LAB_COUNT3250 = "lab_count"
    private const val KEY_LAST_LAB3250 = "last_lab"
    private const val KEY_JOB_TYPE3250 = "job_type"
    private const val KEY_VISION_TYPE3250 = "vision_type"
    private const val KEY_FRAME_TYPE3250 = "frame_type"

    fun loadLaboratories3250(context3250: Context): List<LaboratoryProfile3250> {
        val prefs3250 = context3250.getSharedPreferences(PREFS3250, Context.MODE_PRIVATE)
        val count3250 = prefs3250.getInt(KEY_LAB_COUNT3250, 0).coerceAtLeast(0)
        return LaboratoryProfile3250.withoutLegacyGeneric3250(buildList {
            for (i3250 in 0 until count3250) {
                val name3250 = prefs3250.getString("lab_${i3250}_name", null)?.trim().orEmpty()
                val code3250 = prefs3250.getString("lab_${i3250}_code", null)?.trim().orEmpty()
                if (name3250.isNotEmpty()) {
                    add(LaboratoryProfile3250(name3250, code3250.ifEmpty { "0" }))
                }
            }
        })
    }

    fun saveLaboratories3250(context3250: Context, labs3250: List<LaboratoryProfile3250>) {
        val prefs3250 = context3250.getSharedPreferences(PREFS3250, Context.MODE_PRIVATE)
        val oldCount3250 = prefs3250.getInt(KEY_LAB_COUNT3250, 0).coerceAtLeast(0)
        prefs3250.edit().apply {
            for (i3250 in 0 until oldCount3250) {
                remove("lab_${i3250}_name")
                remove("lab_${i3250}_code")
            }
            putInt(KEY_LAB_COUNT3250, labs3250.size)
            labs3250.forEachIndexed { index3250, lab3250 ->
                putString("lab_${index3250}_name", lab3250.name3250.trim())
                putString("lab_${index3250}_code", lab3250.customerCode3250.trim().ifEmpty { "0" })
            }
        }.apply()
    }

    fun lastLaboratoryName3250(context3250: Context): String? =
        context3250.getSharedPreferences(PREFS3250, Context.MODE_PRIVATE)
            .getString(KEY_LAST_LAB3250, null)

    fun saveLastLaboratory3250(context3250: Context, name3250: String) {
        context3250.getSharedPreferences(PREFS3250, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_LAB3250, name3250)
            .apply()
    }

    fun savedJobType3250(context3250: Context): JobType3250 =
        WorkDataDraft3250.parseLegacyJobType3250(
            context3250.getSharedPreferences(PREFS3250, Context.MODE_PRIVATE)
                .getString(KEY_JOB_TYPE3250, null)
        )

    fun savedVisionType3250(context3250: Context): VisionType3250 =
        WorkDataDraft3250.parseLegacyVisionType3250(
            context3250.getSharedPreferences(PREFS3250, Context.MODE_PRIVATE)
                .getString(KEY_VISION_TYPE3250, null)
        )

    fun savedFrameType3250(context3250: Context): FrameType3250 =
        WorkDataDraft3250.parseLegacyFrameType3250(
            context3250.getSharedPreferences(PREFS3250, Context.MODE_PRIVATE)
                .getString(KEY_FRAME_TYPE3250, null)
        )

    fun saveGeneralSelections3250(
        context3250: Context,
        jobType3250: JobType3250,
        visionType3250: VisionType3250,
        frameType3250: FrameType3250
    ) {
        context3250.getSharedPreferences(PREFS3250, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JOB_TYPE3250, jobType3250.name)
            .putString(KEY_VISION_TYPE3250, visionType3250.name)
            .putString(KEY_FRAME_TYPE3250, frameType3250.name)
            .apply()
    }
}
