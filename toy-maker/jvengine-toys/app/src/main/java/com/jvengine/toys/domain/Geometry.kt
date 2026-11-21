package com.jvengine.toys.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

data class Pt(val x: Double, val y: Double)

data class PartGeometry(
    val id: String,
    val shape: String,
    val quantity: Int,
    val cutMethod: String,
    val thicknessMm: Double?,
    val outline: List<Pt>,
    val areaMm2: Double,
    val volumeMm3: Double,
    val extentMm: Double,
)

object Geometry {
    private const val CIRCLE_SEGMENTS = 48
    private const val BLADE_WIDTH_RATIO = 0.2
    private const val STAR_INNER_RATIO = 0.4

    fun part(p: Part, values: Map<String, Double>): PartGeometry {
        val s = p.size.mapValues { it.value.resolve(values) }
        val quantity = p.quantity.resolve(values).roundToInt()
        val thickness = p.thickness?.resolve(values)
        if (p.shape == "solid") {
            val d = s.getValue("d")
            val r = d / 2
            val length = s["l"] ?: s["length"] ?: s["h"] ?: s["turns"]?.let { it * d }
            if (length == null) {
                return PartGeometry(p.id, p.shape, quantity, p.cutMethod, null, emptyList(), 0.0, 4.0 / 3.0 * PI * r * r * r, d)
            }
            val volume = PI * r * r * length
            return PartGeometry(p.id, p.shape, quantity, p.cutMethod, null, emptyList(), 0.0, volume, max(d, length))
        }
        val outline = when (p.shape) {
            "rect" -> rectangle(s.getValue("w"), s.getValue("h"))
            "circle" -> circle(s["radius"] ?: (s.getValue("d") / 2))
            "polygon" -> polygon(s)
            else -> throw IllegalArgumentException("Unsupported shape ${p.shape}")
        }
        val area = shoelace(outline)
        val t = thickness ?: 0.0
        val (minX, maxX) = outline.minOf { it.x } to outline.maxOf { it.x }
        val (minY, maxY) = outline.minOf { it.y } to outline.maxOf { it.y }
        return PartGeometry(p.id, p.shape, quantity, p.cutMethod, thickness, outline, area, area * t, max(maxX - minX, maxY - minY))
    }

    fun rectangle(w: Double, h: Double): List<Pt> =
        listOf(Pt(0.0, 0.0), Pt(w, 0.0), Pt(w, h), Pt(0.0, h))

    fun circle(r: Double): List<Pt> = List(CIRCLE_SEGMENTS) { i ->
        val a = 2 * PI * i / CIRCLE_SEGMENTS
        Pt(r + r * cos(a), r + r * sin(a))
    }

    private fun polygon(s: Map<String, Double>): List<Pt> {
        s["radius"]?.let { radius ->
            val arms = s.getValue("arms").roundToInt()
            return List(2 * arms) { i ->
                val r = if (i % 2 == 0) radius else radius * STAR_INNER_RATIO
                val a = PI * i / arms
                Pt(radius + r * cos(a), radius + r * sin(a))
            }
        }
        s["span"]?.let { return rectangle(it, s.getValue("chord")) }
        val length = s.getValue("length")
        return rectangle(length, length * BLADE_WIDTH_RATIO)
    }

    fun shoelace(points: List<Pt>): Double {
        if (points.size < 3) return 0.0
        var sum = 0.0
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            sum += a.x * b.y - b.x * a.y
        }
        return kotlin.math.abs(sum) / 2
    }
}
