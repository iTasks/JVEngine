package com.jvengine.toys.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

object TemplateCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val idPattern = Regex("[a-z0-9_]+")

    fun decode(text: String): Template = json.decodeFromString(Template.serializer(), text)

    fun validate(t: Template): List<String> {
        val errors = mutableListOf<String>()
        if (t.schemaVersion != 1) errors += "schemaVersion must be 1"
        if (!idPattern.matches(t.id)) errors += "invalid id '${t.id}'"
        if (t.category !in Vocab.categories) errors += "unknown category '${t.category}'"
        if (t.use !in Vocab.uses) errors += "unknown use '${t.use}'"
        if (t.materials.isEmpty() || !Vocab.materials.containsAll(t.materials)) errors += "materials must be a non-empty subset of paper, wood, pla_3d"
        if (t.mechanism.power !in Vocab.powers) errors += "unknown power '${t.mechanism.power}'"
        if (t.mechanism.model !in Vocab.models) errors += "unknown model '${t.mechanism.model}'"
        val keys = t.parameters.map { it.key }
        if (keys.distinct().size != keys.size) errors += "duplicate parameter keys"
        t.parameters.forEach { p ->
            if (p.min > p.max) errors += "${p.key}: min > max"
            if (p.default < p.min || p.default > p.max) errors += "${p.key}: default outside min..max"
        }
        val partIds = t.parts.map { it.id }
        if (partIds.distinct().size != partIds.size) errors += "duplicate part ids"
        t.parts.forEach { p ->
            if (!idPattern.matches(p.id)) errors += "invalid part id '${p.id}'"
            if (p.shape !in Vocab.shapes) errors += "${p.id}: unknown shape '${p.shape}'"
            if (p.cutMethod !in Vocab.cutMethods) errors += "${p.id}: unknown cut_method '${p.cutMethod}'"
            if (p.shape != "solid" && p.thickness == null) errors += "${p.id}: flat part needs thickness"
            (p.size.values + listOfNotNull(p.thickness, p.quantity)).forEach { e ->
                val ref = referenceOf(e)
                if (ref != null && ref !in keys) errors += "${p.id}: unknown parameter '$ref'"
            }
        }
        t.joints.forEach { j ->
            if (j.type !in Vocab.jointTypes) errors += "unknown joint type '${j.type}'"
            j.parts.filter { it !in partIds }.forEach { errors += "joint refers to unknown part '$it'" }
        }
        t.feasibility.checks.filter { it !in Vocab.checks }.forEach { errors += "unknown check '$it'" }
        return errors
    }

    private fun referenceOf(e: kotlinx.serialization.json.JsonElement): String? {
        val p = e as? JsonPrimitive ?: return null
        return if (p.doubleOrNull == null) p.content else null
    }
}
