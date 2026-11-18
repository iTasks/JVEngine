package com.jvengine.chemlab

import java.math.BigDecimal
import java.math.RoundingMode

enum class Category(val label: String) {
    PERFUME("Perfume"), BIOFUEL("Biofuel"), PLANT_ENRICHER("Plant enricher"), COLOR("Color / dye")
}

enum class UnitKind(val label: String, val toBase: BigDecimal, val basis: String) {
    GRAM("g", BigDecimal.ONE, "g"), KILOGRAM("kg", BigDecimal("1000"), "g"),
    MILLILITER("mL", BigDecimal.ONE, "mL"), LITER("L", BigDecimal("1000"), "mL")
}

enum class RecordKind(val label: String) {
    EXPERIMENT("Experiment"), SAFETY("Safety evidence"), PATENT("Patent draft"),
    PACKAGING("Packaging"), REVIEW("Product review"), MARKETING("Marketing name"),
    BATCH("Batch record"), ATTACHMENT("Attachment")
}

enum class AssistantAction(val label: String) {
    SEARCH("Search project notes"), COMPARE("Compare latest revisions"),
    CHECK_EVIDENCE("List missing evidence")
}

data class Ingredient(val materialId: Long, val amount: String, val unit: UnitKind)
data class Revision(
    val id: Long, val projectId: Long, val parentId: Long?, val createdAt: Long, val lines: List<Ingredient>
)
data class Proposal(val action: AssistantAction, val query: String, val projectId: Long)
data class AssistantResult(val text: String, val sources: List<String>)

object Formulation {
    private val decimal = Regex("""[0-9]{1,12}(\.[0-9]{1,8})?""")

    fun totals(lines: List<Ingredient>): Map<String, BigDecimal> {
        require(lines.isNotEmpty() && lines.size <= 100) { "Enter 1 to 100 ingredients." }
        require(lines.map { it.materialId }.toSet().size == lines.size) { "Use each material once." }
        return buildMap {
            for (line in lines) {
                require(line.materialId > 0) { "Select a material for every row." }
                require(decimal.matches(line.amount)) { "Enter a decimal amount (up to 8 decimal places)." }
                val value = line.amount.toBigDecimal()
                require(value > BigDecimal.ZERO) { "Amounts must be positive." }
                val basis = line.unit.basis
                put(basis, ((get(basis) ?: BigDecimal.ZERO) + value * line.unit.toBase).stripTrailingZeros())
            }
        }
    }

    fun differences(previous: List<Ingredient>, current: List<Ingredient>): List<Long> {
        fun normalize(lines: List<Ingredient>) = lines.associate {
            it.materialId to (it.unit.basis to (it.amount.toBigDecimal() * it.unit.toBase).stripTrailingZeros())
        }
        val before = normalize(previous)
        val after = normalize(current)
        return (before.keys + after.keys).filter { before[it] != after[it] }
    }
}

object PerfumeBatch {
    private val decimal = Regex("""[0-9]{1,12}(\.[0-9]{1,8})?""")
    private val scale = 4

    data class Note(val name: String, val percent: String)
    data class Result(val fragranceGrams: BigDecimal, val solventGrams: BigDecimal, val noteGrams: Map<String, BigDecimal>)

    fun compute(totalGrams: String, concentratePercent: String, notes: List<Note>): Result {
        val total = parse(totalGrams, "total batch mass")
        val concentrate = parse(concentratePercent, "fragrance concentration")
        require(concentrate <= BigDecimal("100")) { "Fragrance concentration cannot exceed 100%." }
        require(notes.isNotEmpty() && notes.size <= 100) { "Enter 1 to 100 notes." }
        require(notes.map { it.name.trim() }.toSet().size == notes.size) { "Use each note once." }
        val percents = notes.map { parse(it.percent, "note ${it.name}") }
        require(percents.fold(BigDecimal.ZERO, BigDecimal::add).compareTo(BigDecimal("100")) == 0) {
            "Note percentages must total 100%."
        }
        val fragrance = total.multiply(concentrate).divide(BigDecimal("100"), scale, RoundingMode.HALF_EVEN)
        val solvent = total.subtract(fragrance).setScale(scale, RoundingMode.HALF_EVEN)
        val noteGrams = notes.zip(percents).associate { (note, percent) ->
            note.name.trim() to fragrance.multiply(percent).divide(BigDecimal("100"), scale, RoundingMode.HALF_EVEN)
        }
        return Result(fragrance, solvent, noteGrams)
    }

    private fun parse(text: String, label: String): BigDecimal {
        require(decimal.matches(text.trim())) { "Enter a decimal value for $label." }
        val value = text.trim().toBigDecimal()
        require(value > BigDecimal.ZERO) { "$label must be positive." }
        return value
    }
}
