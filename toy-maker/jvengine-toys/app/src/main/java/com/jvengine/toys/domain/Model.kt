package com.jvengine.toys.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

@Serializable
data class Template(
    val schemaVersion: Int,
    val id: String,
    val name: String,
    val category: String,
    val summary: String,
    val materials: List<String>,
    val use: String,
    val parameters: List<Parameter>,
    val parts: List<Part>,
    val joints: List<Joint> = emptyList(),
    val mechanism: Mechanism,
    val tolerances: Tolerances,
    val feasibility: Feasibility,
    val assembly: List<String>,
)

@Serializable
data class Parameter(
    val key: String,
    val label: String = key,
    val unit: String,
    val default: Double,
    val min: Double,
    val max: Double,
)

@Serializable
data class Part(
    val id: String,
    val shape: String,
    val size: Map<String, JsonElement>,
    val thickness: JsonElement? = null,
    val quantity: JsonElement = JsonPrimitive(1),
    @SerialName("cut_method") val cutMethod: String,
)

@Serializable
data class Joint(
    val type: String,
    val parts: List<String>,
    val clearance: JsonElement = JsonPrimitive(0),
)

@Serializable
data class Mechanism(
    val power: String,
    val model: String,
    val inputs: List<String> = emptyList(),
    val outputs: List<Output>,
)

@Serializable
data class Output(val name: String, val unit: String)

@Serializable
data class Tolerances(
    @SerialName("kerf_mm") val kerfMm: Double,
    @SerialName("fit_clearance_mm") val fitClearanceMm: Double,
    @SerialName("min_wall_mm") val minWallMm: Double,
    @SerialName("print_overhang_deg") val printOverhangDeg: Double,
    @SerialName("min_tab_mm") val minTabMm: Double,
)

@Serializable
data class Feasibility(
    val checks: List<String>,
    @SerialName("cost_basis") val costBasis: String = "",
)

object Vocab {
    val categories = setOf("manual", "spring", "rubber_band", "string", "electric", "doll")
    val uses = setOf("diy", "mass_production", "both")
    val materials = setOf("paper", "wood", "pla_3d")
    val powers = setOf("manual", "spring", "rubber_band", "string", "battery")
    val models = setOf("rolling_glide", "spin_decay", "yoyo_spin", "spring_energy", "band_torque", "dc_motor", "joint_pose")
    val shapes = setOf("rect", "circle", "polygon", "solid")
    val cutMethods = setOf("paper_cut", "cnc", "laser", "print", "hand")
    val jointTypes = setOf("tab_slot", "press_fit", "pin", "hinge", "axle", "glue")
    val checks = setOf("min_wall", "overhang", "kerf_fit", "tab_width", "part_fit", "cost_estimate", "time_estimate")
}

/** Resolves a template value that is either a literal number or a parameter key. */
fun JsonElement.resolve(values: Map<String, Double>): Double {
    val primitive = this as? JsonPrimitive ?: throw IllegalArgumentException("Expected number or parameter key: $this")
    primitive.doubleOrNull?.let { return it }
    return values[primitive.content] ?: throw IllegalArgumentException("Unknown parameter key: ${primitive.content}")
}
