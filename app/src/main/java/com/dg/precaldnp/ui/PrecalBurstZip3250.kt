package com.dg.precaldnp.ui

import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Guarda bytes originales; no decodifica, reorienta ni recomprime los JPEG. */
object PrecalBurstZip3250 {
    data class Frame3250(val index3250: Int, val original3250: File)

    fun write3250(
        destination3250: File,
        frames3250: List<Frame3250>,
        manifest3250: String
    ): File {
        require(!destination3250.exists()) { "archive_already_exists" }
        require(frames3250.all { it.index3250 >= 0 }) { "negative_capture_index" }
        require(frames3250.map { it.index3250 }.distinct().size == frames3250.size) {
            "duplicate_capture_index"
        }
        frames3250.forEach { require(it.original3250.isFile) { "missing_original_${it.index3250}" } }
        val parent3250 = requireNotNull(destination3250.absoluteFile.parentFile)
        check(parent3250.isDirectory || parent3250.mkdirs()) { "archive_directory_unavailable" }
        val pending3250 = File(parent3250, destination3250.name + ".part-" + UUID.randomUUID())
        try {
            ZipOutputStream(pending3250.outputStream().buffered()).use { zip3250 ->
                zip3250.setLevel(Deflater.NO_COMPRESSION)
                zip3250.putNextEntry(ZipEntry("manifest.json"))
                zip3250.write(manifest3250.toByteArray(Charsets.UTF_8))
                zip3250.closeEntry()
                frames3250.forEach { frame3250 ->
                    val name3250 = String.format(Locale.US, "originals/shot_%03d.jpg", frame3250.index3250)
                    zip3250.putNextEntry(ZipEntry(name3250))
                    frame3250.original3250.inputStream().use { it.copyTo(zip3250) }
                    zip3250.closeEntry()
                }
            }
            check(pending3250.renameTo(destination3250)) { "archive_publish_failed" }
            return destination3250
        } finally {
            if (pending3250.exists()) pending3250.delete()
        }
    }
}
