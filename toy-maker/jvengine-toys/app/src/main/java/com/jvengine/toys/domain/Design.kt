package com.jvengine.toys.domain

import kotlin.math.roundToInt

enum class Status { PASS, WARN, FAIL, INFO, SKIPPED }

data class CheckResult(val id: String, val status: Status, val detail: String)

data class Estimate(
    val materialCostEur: Double,
    val hardwareCostEur: Double,
    val diyMinutes: Double,
    val batchMinutesPerUnit: Double,
    val batchCostEurPerUnit: Double,
) {
    val diyCostEur: Double get() = materialCostEur + hardwareCostEur
}

data class Evaluation(
    val template: Template,
    val material: String,
    val values: Map<String, Double>,
    val parts: List<PartGeometry>,
    val outputs: Map<String, Double>,
    val checks: List<CheckResult>,
    val estimate: Estimate,
)

object Design {
    const val BATCH_SIZE = 100
    private const val PRINT_LIMIT_MM = 220.0
    private const val OTHER_LIMIT_MM = 600.0
    private const val BATCH_DISCOUNT = 0.8
    private const val LABOUR_EUR_PER_MIN = 0.2
    private const val PAPER_EUR_PER_MM2 = 5e-7
    private const val WOOD_EUR_PER_MM3 = 2e-6
    private const val PLA_EUR_PER_MM3 = 3.1e-5
    private const val PAPER_HARDWARE_EUR = 0.10
    private val diyMinutes = mapOf("hand" to 5.0, "paper_cut" to 4.0, "laser" to 2.0, "cnc" to 5.0, "print" to 45.0)
    private val batchMinutes = mapOf("hand" to 1.0, "paper_cut" to 0.2, "laser" to 0.1, "cnc" to 0.3, "print" to 0.6)

    fun clampValues(t: Template, raw: Map<String, Double>): Map<String, Double> =
        t.parameters.associate { p -> p.key to (raw[p.key] ?: p.default).coerceIn(p.min, p.max) }

    fun evaluate(t: Template, raw: Map<String, Double>, material: String): Evaluation {
        require(material in t.materials) { "Material $material is not supported by ${t.id}" }
        val values = clampValues(t, raw)
        val parts = t.parts.map { Geometry.part(it, values) }
        val outputs = Simulation.run(t, values).filterKeys { key -> t.mechanism.outputs.any { it.name == key } }
        return Evaluation(t, material, values, parts, outputs, checks(t, parts, material), estimate(parts, material))
    }

    fun checks(t: Template, parts: List<PartGeometry>, material: String): List<CheckResult> = t.feasibility.checks.map { id ->
        when (id) {
            "min_wall" -> {
                val thin = parts.filter { it.thicknessMm != null && it.cutMethod != "paper_cut" && it.thicknessMm < t.tolerances.minWallMm }
                if (thin.isEmpty()) CheckResult(id, Status.PASS, "All flat parts meet ${t.tolerances.minWallMm} mm")
                else CheckResult(id, Status.FAIL, "Too thin: " + thin.joinToString { it.id })
            }
            "kerf_fit" -> if (t.tolerances.kerfMm > t.tolerances.fitClearanceMm) {
                CheckResult(id, Status.WARN, "Kerf ${t.tolerances.kerfMm} mm exceeds fit clearance ${t.tolerances.fitClearanceMm} mm")
            } else CheckResult(id, Status.PASS, "Kerf fits within clearance")
            "tab_width" -> {
                val tabParts = t.joints.filter { it.type == "tab_slot" }.flatMap { it.parts }.toSet()
                val thin = parts.filter { it.id in tabParts && it.thicknessMm != null && it.thicknessMm < t.tolerances.minTabMm }
                if (thin.isEmpty()) CheckResult(id, Status.PASS, "Tabs meet ${t.tolerances.minTabMm} mm")
                else CheckResult(id, Status.FAIL, "Tab too thin: " + thin.joinToString { it.id })
            }
            "part_fit" -> {
                val limit = if (material == "pla_3d") PRINT_LIMIT_MM else OTHER_LIMIT_MM
                val big = parts.filter { it.extentMm > limit }
                if (big.isEmpty()) CheckResult(id, Status.PASS, "All parts fit ${limit.roundToInt()} mm")
                else CheckResult(id, Status.FAIL, "Exceeds ${limit.roundToInt()} mm: " + big.joinToString { it.id })
            }
            "cost_estimate" -> CheckResult(id, Status.INFO, "Material cost %.2f EUR (DIY)".format(estimate(parts, material).diyCostEur))
            "time_estimate" -> CheckResult(id, Status.INFO, "%.0f min DIY per unit".format(estimate(parts, material).diyMinutes))
            "overhang" -> CheckResult(id, Status.SKIPPED, "Print orientation not modelled yet")
            else -> CheckResult(id, Status.SKIPPED, "Unknown check")
        }
    }

    fun estimate(parts: List<PartGeometry>, material: String): Estimate {
        var materialTotal = 0.0
        var hardware = 0.0
        var diy = 0.0
        var batch = 0.0
        for (p in parts) {
            val pieces = p.quantity.toDouble()
            val isSolid = p.thicknessMm == null
            val unitCost = when {
                isSolid && material == "paper" -> { hardware += PAPER_HARDWARE_EUR * pieces; 0.0 }
                isSolid || material != "paper" -> p.volumeMm3 * if (material == "wood") WOOD_EUR_PER_MM3 else PLA_EUR_PER_MM3
                else -> p.areaMm2 * PAPER_EUR_PER_MM2
            }
            materialTotal += unitCost * pieces
            diy += (diyMinutes[p.cutMethod] ?: 0.0) * pieces
            batch += (batchMinutes[p.cutMethod] ?: 0.0) * pieces
        }
        val batchCostPerUnit = materialTotal * BATCH_DISCOUNT + batch * LABOUR_EUR_PER_MIN
        return Estimate(materialTotal, hardware, diy, batch, batchCostPerUnit)
    }
}
