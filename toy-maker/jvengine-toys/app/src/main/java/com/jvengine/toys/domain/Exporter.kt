package com.jvengine.toys.domain

import java.io.File
import java.util.Locale
import kotlin.math.min

object Exporter {
    private val flatCuts = setOf("paper_cut", "laser", "cnc")

    fun export(e: Evaluation, dir: File, logo: Logo? = null): List<File> {
        dir.mkdirs()
        val written = mutableListOf<File>()
        written += File(dir, "summary.txt").apply { writeText(summary(e)) }
        written += File(dir, "bill_of_materials.csv").apply { writeText(bom(e)) }
        written += File(dir, "assembly.txt").apply { writeText(e.template.assembly.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n") + "\n") }
        val flat = e.parts.filter { it.thicknessMm != null && it.cutMethod in flatCuts }
        val logoPart = logo?.let { l ->
            l.partId?.let { id -> flat.firstOrNull { it.id == id } ?: throw IllegalArgumentException("Logo part $id is not a flat part") }
                ?: flat.firstOrNull()
        }
        flat.forEach { p ->
            written += File(dir, "${p.id}.svg").apply { writeText(svg(p, if (p.id == logoPart?.id) logo else null)) }
        }
        return written
    }

    fun patentDraft(e: Evaluation, dir: File, logo: Logo? = null): File {
        dir.mkdirs()
        return File(dir, "patent_draft.txt").apply { writeText(PatentDraft.draft(e, logo)) }
    }

    fun summary(e: Evaluation): String = buildString {
        appendLine("${e.template.name} (${e.template.id}) - material: ${e.material}")
        e.template.parameters.forEach { p -> appendLine("${p.label}: ${fmt(e.values.getValue(p.key))} ${p.unit}") }
        appendLine("Simulation:")
        e.outputs.forEach { (k, v) -> appendLine("  $k: ${fmt(v)}") }
        appendLine("Feasibility:")
        e.checks.forEach { appendLine("  [${it.status}] ${it.id}: ${it.detail}") }
        val est = e.estimate
        appendLine(String.format(Locale.ROOT, "DIY: %.2f EUR material, %.0f min per unit", est.diyCostEur, est.diyMinutes))
        appendLine(String.format(Locale.ROOT, "Batch of ${Design.BATCH_SIZE}: %.2f EUR per unit, %.1f min labour per unit", est.batchCostEurPerUnit, est.batchMinutesPerUnit))
    }

    fun bom(e: Evaluation): String = buildString {
        appendLine("part,shape,quantity,thickness_mm,cut_method,extent_mm")
        e.parts.forEach { p ->
            appendLine("${p.id},${p.shape},${p.quantity},${p.thicknessMm ?: ""},${p.cutMethod},${fmt(p.extentMm)}")
        }
    }

    fun svg(p: PartGeometry, logo: Logo? = null): String {
        val minX = p.outline.minOf { it.x }
        val minY = p.outline.minOf { it.y }
        val w = p.outline.maxOf { it.x } - minX
        val h = p.outline.maxOf { it.y } - minY
        val points = p.outline.joinToString(" ") { "${fmt(it.x - minX)},${fmt(it.y - minY)}" }
        val image = logo?.let { l ->
            val margin = 2.0
            val iw = min(l.widthMm, w - 2 * margin)
            val ih = min(l.heightMm, h - 2 * margin)
            if (iw > 0 && ih > 0) {
                "\n  <image href=\"${l.file}\" x=\"${fmt(margin)}\" y=\"${fmt(margin)}\" width=\"${fmt(iw)}\" height=\"${fmt(ih)}\" preserveAspectRatio=\"xMidYMid meet\"/>"
            } else ""
        } ?: ""
        return """<svg xmlns="http://www.w3.org/2000/svg" width="${fmt(w)}mm" height="${fmt(h)}mm" viewBox="0 0 ${fmt(w)} ${fmt(h)}">""" +
            "\n  <polygon points=\"$points\" fill=\"none\" stroke=\"black\" stroke-width=\"0.1\"/>$image\n</svg>\n"
    }

    private fun fmt(v: Double): String = String.format(Locale.ROOT, "%.2f", v)
}
