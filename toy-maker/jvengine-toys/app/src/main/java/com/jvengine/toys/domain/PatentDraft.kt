package com.jvengine.toys.domain

import java.util.Locale

object PatentDraft {
    const val DISCLAIMER = "DRAFT FOR REVIEW BY A REGISTERED PATENT ATTORNEY. This is not legal advice. " +
        "Run a prior-art search before filing. Patent law protects the mechanism, not the toy's name or look."

    fun draft(e: Evaluation, logo: Logo? = null): String = buildString {
        val t = e.template
        appendLine("PATENT DRAFT: ${t.name}")
        appendLine(DISCLAIMER)
        appendLine()
        appendLine("TITLE")
        appendLine("${t.name} with ${t.mechanism.power.replace('_', ' ')} power and parametric dimensions")
        appendLine()
        appendLine("TECHNICAL FIELD")
        appendLine("The invention relates to ${t.category.replace('_', ' ')} toys for ${t.use.replace('_', ' ')} manufacture.")
        appendLine()
        appendLine("SUMMARY")
        appendLine(t.summary)
        appendLine("Material: ${e.material}. Power source: ${t.mechanism.power}. Simulation model: ${t.mechanism.model}.")
        appendLine()
        appendLine("PARAMETERS (example values)")
        t.parameters.forEach { p -> appendLine("- ${p.label}: ${fmt(e.values.getValue(p.key))} ${p.unit} (range ${fmt(p.min)} to ${fmt(p.max)})") }
        appendLine()
        appendLine("PARTS AND JOINTS")
        e.parts.forEach { p -> appendLine("- ${p.id} (${p.shape}, quantity ${p.quantity}, cut ${p.cutMethod})") }
        t.joints.forEach { j -> appendLine("- joint ${j.type}: ${j.parts.joinToString(" to ")}") }
        appendLine()
        appendLine("ASSEMBLY")
        t.assembly.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
        appendLine()
        appendLine("OUTPUTS (first-order simulation)")
        e.outputs.forEach { (k, v) -> appendLine("- $k: ${fmt(v)}") }
        if (logo != null) {
            appendLine()
            appendLine("ORNAMENTATION")
            appendLine("A user-supplied logo (${logo.file}) may be printed or cut on the part. " +
                "A logo is usually protected by trademark or design rights, not by a patent. Consider a separate filing.")
        }
        appendLine()
        appendLine("CLAIMS (skeleton, to be written by the attorney)")
        appendLine("1. A toy comprising: ${e.parts.joinToString { it.id }}, joined by ${t.joints.joinToString { it.type }.ifEmpty { "a fixed connection" }}, " +
            "wherein the ${t.mechanism.power} power source drives ${t.mechanism.outputs.joinToString { it.name }}.")
        appendLine("2. The toy of claim 1, wherein the dimensions are defined by parameters, each within a stated range.")
        appendLine("3. The toy of claim 1, wherein the toy is formed from ${e.material}.")
        appendLine()
        appendLine("ABSTRACT")
        appendLine("A ${t.category.replace('_', ' ')} toy with parametric parts and a ${t.mechanism.power} power mechanism, " +
            "designed for ${t.use.replace('_', ' ')} manufacture.")
    }

    private fun fmt(v: Double): String = String.format(Locale.ROOT, "%.2f", v)
}
