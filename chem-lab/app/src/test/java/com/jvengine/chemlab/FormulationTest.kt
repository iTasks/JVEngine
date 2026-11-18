package com.jvengine.chemlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FormulationTest {
    @Test fun massAndVolumeHaveSeparateTotals() {
        val totals = Formulation.totals(listOf(
            Ingredient(1, "1.25", UnitKind.KILOGRAM),
            Ingredient(2, "50", UnitKind.GRAM),
            Ingredient(3, "0.5", UnitKind.LITER)
        ))
        assertEquals(mapOf("g" to "1300", "mL" to "500"), totals.mapValues { it.value.toPlainString() })
    }

    @Test fun invalidAmountsAndDuplicateMaterialsAreRejected() {
        for (invalid in listOf("0", "-1", "1e10", "0.123456789", "")) {
            assertThrows(IllegalArgumentException::class.java) {
                Formulation.totals(listOf(Ingredient(1, invalid, UnitKind.GRAM)))
            }
        }
        val ingredient = Ingredient(1, "1", UnitKind.GRAM)
        assertThrows(IllegalArgumentException::class.java) { Formulation.totals(listOf(ingredient, ingredient)) }
    }

    @Test fun comparisonHandlesEquivalentUnitsButDoesNotConvertMassToVolume() {
        val original = listOf(Ingredient(1, "1000", UnitKind.GRAM))
        assertEquals(emptyList<Long>(), Formulation.differences(original, listOf(Ingredient(1, "1.0", UnitKind.KILOGRAM))))
        assertEquals(listOf(1L), Formulation.differences(original, listOf(Ingredient(1, "1", UnitKind.LITER))))
    }
}
