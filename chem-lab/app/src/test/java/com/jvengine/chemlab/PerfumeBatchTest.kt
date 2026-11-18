package com.jvengine.chemlab

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PerfumeBatchTest {
    private val notes = listOf(
        PerfumeBatch.Note("Top", "30"), PerfumeBatch.Note("Heart", "50"), PerfumeBatch.Note("Base", "20")
    )

    @Test fun splitsBatchIntoSolventAndNoteMasses() {
        val result = PerfumeBatch.compute("100", "20", notes)
        assertEquals(BigDecimal("20.0000"), result.fragranceGrams)
        assertEquals(BigDecimal("80.0000"), result.solventGrams)
        assertEquals(
            mapOf("Top" to "6.0000", "Heart" to "10.0000", "Base" to "4.0000"),
            result.noteGrams.mapValues { it.value.toPlainString() }
        )
    }

    @Test fun rejectsInvalidInputs() {
        assertThrows(IllegalArgumentException::class.java) { PerfumeBatch.compute("0", "20", notes) }
        assertThrows(IllegalArgumentException::class.java) { PerfumeBatch.compute("100", "101", notes) }
        assertThrows(IllegalArgumentException::class.java) { PerfumeBatch.compute("100", "1e2", notes) }
        assertThrows(IllegalArgumentException::class.java) {
            PerfumeBatch.compute("100", "20", listOf(PerfumeBatch.Note("Top", "30"), PerfumeBatch.Note("Base", "60")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PerfumeBatch.compute("100", "20", listOf(PerfumeBatch.Note("Top", "50"), PerfumeBatch.Note("Top", "50")))
        }
    }
}
