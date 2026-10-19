package com.dg.precaldnp.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

class PrecalBurstZipTest3250 {
    private fun inDirectory3250(test3250: (File) -> Unit) {
        val directory3250 = Files.createTempDirectory("precal-burst-test").toFile()
        try { test3250(directory3250) } finally { directory3250.deleteRecursively() }
    }

    @Test fun originalsAreByteIdenticalAndKeepCaptureIndices3250() = inDirectory3250 { dir3250 ->
        val bytes3250 = byteArrayOf(-1, -40, -1, -31, 0, 8, 69, 120, 105, 102, 0, -1, -39)
        val first3250 = File(dir3250, "camera-a.jpg").apply { writeBytes(bytes3250) }
        val last3250 = File(dir3250, "camera-e.jpg").apply { writeBytes(bytes3250.reversedArray()) }
        val output3250 = File(dir3250, "session.zip")
        val metadata3250 = "{\"selected_index\":4,\"failed_indices\":[1,2,3]}"
        PrecalBurstZip3250.write3250(output3250, listOf(
            PrecalBurstZip3250.Frame3250(0, first3250),
            PrecalBurstZip3250.Frame3250(4, last3250)
        ), metadata3250)
        ZipFile(output3250).use { zip3250 ->
            assertEquals(setOf("manifest.json", "originals/shot_000.jpg", "originals/shot_004.jpg"),
                zip3250.entries().asSequence().map { it.name }.toSet())
            assertArrayEquals(bytes3250, zip3250.getInputStream(zip3250.getEntry("originals/shot_000.jpg")).readBytes())
            assertArrayEquals(bytes3250.reversedArray(), zip3250.getInputStream(zip3250.getEntry("originals/shot_004.jpg")).readBytes())
            assertEquals(metadata3250, zip3250.getInputStream(zip3250.getEntry("manifest.json")).reader(Charsets.UTF_8).readText())
        }
        assertArrayEquals(bytes3250, first3250.readBytes())
        assertTrue(last3250.exists())
    }

    @Test fun noSelectedFrameStillProducesDiagnostic3250() = inDirectory3250 { dir3250 ->
        val output3250 = File(dir3250, "failed-session.zip")
        PrecalBurstZip3250.write3250(output3250, emptyList(), "{\"selected_index\":null,\"captured_count\":0}")
        ZipFile(output3250).use { zip3250 ->
            assertEquals(1, zip3250.size())
            assertTrue(zip3250.getInputStream(zip3250.getEntry("manifest.json")).reader().readText().contains("null"))
        }
    }

    @Test fun missingOriginalDoesNotPublishPartialArchive3250() = inDirectory3250 { dir3250 ->
        val output3250 = File(dir3250, "missing.zip")
        assertThrows(Exception::class.java) {
            PrecalBurstZip3250.write3250(output3250,
                listOf(PrecalBurstZip3250.Frame3250(2, File(dir3250, "missing.jpg"))), "{}")
        }
        assertFalse(output3250.exists())
        assertFalse(dir3250.listFiles().orEmpty().any { it.name.contains(".part-") })
    }

    @Test fun duplicateIndicesAreRejected3250() = inDirectory3250 { dir3250 ->
        val source3250 = File(dir3250, "original.jpg").apply { writeText("original") }
        val output3250 = File(dir3250, "duplicate.zip")
        assertThrows(IllegalArgumentException::class.java) {
            PrecalBurstZip3250.write3250(output3250, listOf(
                PrecalBurstZip3250.Frame3250(0, source3250),
                PrecalBurstZip3250.Frame3250(0, source3250)
            ), "{}")
        }
        assertFalse(output3250.exists())
    }

    @Test fun existingArchiveIsNeverOverwritten3250() = inDirectory3250 { dir3250 ->
        val output3250 = File(dir3250, "previous.zip").apply { writeText("previous session") }
        assertThrows(IllegalArgumentException::class.java) {
            PrecalBurstZip3250.write3250(output3250, emptyList(), "{}")
        }
        assertEquals("previous session", output3250.readText())
    }

    @Test fun negativeCaptureIndexCannotCreateEntry3250() = inDirectory3250 { dir3250 ->
        val source3250 = File(dir3250, "source.jpg").apply { writeText("original") }
        assertThrows(IllegalArgumentException::class.java) {
            PrecalBurstZip3250.write3250(File(dir3250, "invalid.zip"),
                listOf(PrecalBurstZip3250.Frame3250(-1, source3250)), "{}")
        }
    }
}
