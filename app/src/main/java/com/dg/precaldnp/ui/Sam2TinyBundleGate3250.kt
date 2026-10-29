package com.dg.precaldnp.ui

import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Fail-closed gate for the SAM2 Tiny experiment.
 *
 * The existing Large encoder/decoder and cached Large features must NEVER be
 * silently reused as a Tiny EVF checkpoint. Matching tensor shapes does not
 * establish that the trained fusion weights are compatible.
 *
 * No Tiny inference is activated until a complete, separately converted and
 * validated EVF model bundle is supplied.
 */
internal object Sam2TinyBundleGate3250 {
    private val required = listOf("preprocess.onnx", "encoder.onnx",
        "image_text_prompt.onnx", "decoder.onnx")

    data class VerifiedBundle(val directory: File, val lineage: String)

    fun validate(folder: File): VerifiedBundle {
        val manifestFile = File(folder, "manifest.json")
        check(manifestFile.isFile) { "SAM2_TINY_MANIFEST_MISSING" }
        val manifest = JSONObject(manifestFile.readText())
        check(manifest.getString("modelFamily") == "EVF_SAM2_TINY") {
            "SAM2_TINY_WRONG_FAMILY"
        }
        check(manifest.getString("samBackbone") == "sam2_hiera_t") {
            "SAM2_TINY_WRONG_BACKBONE"
        }
        check(manifest.getString("prompt") == "eyeglass") {
            "SAM2_TINY_WRONG_PROMPT"
        }
        check(manifest.getBoolean("trainedFusionVerified")) {
            "SAM2_TINY_FUSION_NOT_VERIFIED"
        }
        val lineage = manifest.getString("checkpointLineage")
        check(lineage.isNotBlank()) { "SAM2_TINY_LINEAGE_MISSING" }
        val files = manifest.getJSONObject("files")
        for (name in required) {
            val spec = files.getJSONObject(name)
            val file = File(folder, name)
            check(file.isFile && file.length() == spec.getLong("bytes")) {
                "SAM2_TINY_INVALID_FILE_$name"
            }
            val sha = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(1024 * 1024)
                while (true) {
                    val count = input.read(buf)
                    if (count < 0) break
                    sha.update(buf, 0, count)
                }
            }
            val actual = sha.digest().joinToString("") { "%02x".format(it) }
            check(actual == spec.getString("sha256")) {
                "SAM2_TINY_HASH_MISMATCH_$name"
            }
        }
        return VerifiedBundle(folder, lineage)
    }
}
