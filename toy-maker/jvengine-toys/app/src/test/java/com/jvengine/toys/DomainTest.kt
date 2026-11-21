package com.jvengine.toys

import com.jvengine.toys.domain.Design
import com.jvengine.toys.domain.DesignAssistant
import com.jvengine.toys.domain.Exporter
import com.jvengine.toys.domain.Geometry
import com.jvengine.toys.domain.Logo
import com.jvengine.toys.domain.PatentDraft
import com.jvengine.toys.domain.Status
import com.jvengine.toys.domain.TemplateCodec
import com.jvengine.toys.domain.Template
import java.io.File
import kotlin.math.PI
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class DomainTest {
    private val templatesDir = File(System.getProperty("templates.dir") ?: "../../templates")

    private fun loadAll(): List<Template> = templatesDir.listFiles { f -> f.extension == "json" }!!
        .sortedBy { it.name }
        .map { TemplateCodec.decode(it.readText()) }

    @Test
    fun allTemplatesDecodeAndValidate() {
        val templates = loadAll()
        assertEquals(13, templates.size)
        templates.forEach { t -> assertEquals(emptyList(), TemplateCodec.validate(t), "template ${t.id}") }
    }

    @Test
    fun defaultsProduceDeclaredOutputsAndNoFailure() {
        loadAll().forEach { t ->
            val material = t.materials.first()
            val e = Design.evaluate(t, emptyMap(), material)
            t.mechanism.outputs.forEach { out ->
                assertTrue(e.outputs.containsKey(out.name), "${t.id} missing output ${out.name}")
            }
            val failing = e.checks.filter { it.status == Status.FAIL }
            assertTrue(failing.isEmpty(), "${t.id} failing checks: $failing")
        }
    }

    @Test
    fun outOfRangeValuesAreClamped() {
        val t = loadAll().first { it.id == "manual_car" }
        val e = Design.evaluate(t, mapOf("body_length" to 9999.0), t.materials.first())
        assertEquals(t.parameters.first { it.key == "body_length" }.max, e.values["body_length"])
    }

    @Test
    fun circleAreaIsWithinOnePercent() {
        val pts = Geometry.circle(10.0)
        val area = Geometry.shoelace(pts)
        assertTrue(kotlin.math.abs(area - PI * 100) / (PI * 100) < 0.01)
    }

    @Test
    fun batchMinutesAreLowerThanDiyMinutes() {
        loadAll().forEach { t ->
            val e = Design.evaluate(t, emptyMap(), t.materials.first())
            assertTrue(e.estimate.batchMinutesPerUnit < e.estimate.diyMinutes, "${t.id} batch not cheaper in time")
        }
    }

    @Test
    fun invalidTemplateIsRejected() {
        val text = File(templatesDir, "manual_car.json").readText().replace(Regex("\"category\"\\s*:\\s*\"[^\"]*\""), "\"category\": \"spaceship\"")
        val problems = TemplateCodec.validate(TemplateCodec.decode(text))
        assertTrue(problems.isNotEmpty())
    }

    @Test
    fun assistantFindsTemplatesByName() {
        val templates = loadAll()
        assertEquals("manual_glider", DesignAssistant.bestMatch("a paper glider that flies", templates)?.id)
        assertEquals("string_yoyo", DesignAssistant.bestMatch("yo-yo", templates)?.id)
        assertEquals(null, DesignAssistant.bestMatch("zzz", templates))
    }

    @Test
    fun exporterWritesFiles() {
        val t = loadAll().first { it.id == "manual_glider" }
        val dir = kotlin.io.path.createTempDirectory("toys").toFile()
        val files = Exporter.export(Design.evaluate(t, emptyMap(), "paper"), dir)
        assertTrue(files.any { it.name == "summary.txt" })
        assertTrue(files.any { it.name == "bill_of_materials.csv" })
        assertTrue(files.any { it.extension == "svg" })
        dir.deleteRecursively()
    }

    @Test
    fun logoIsPlacedOnFirstFlatPart() {
        val t = loadAll().first { it.id == "manual_glider" }
        val dir = kotlin.io.path.createTempDirectory("toys").toFile()
        Exporter.export(Design.evaluate(t, emptyMap(), "paper"), dir, Logo("logo.png", 20.0, 10.0))
        val withLogo = dir.listFiles { f -> f.extension == "svg" }!!.filter { it.readText().contains("<image href=\"logo.png\"") }
        assertEquals(1, withLogo.size)
        dir.deleteRecursively()
    }

    @Test
    fun logoFileNameIsRestricted() {
        assertFailsWith<IllegalArgumentException> { Logo("../evil.png", 10.0, 10.0) }
        assertFailsWith<IllegalArgumentException> { Logo("a\"b.png", 10.0, 10.0) }
        assertFailsWith<IllegalArgumentException> { Logo("logo.png", 0.0, 10.0) }
    }

    @Test
    fun patentDraftIncludesDisclaimerAndClaims() {
        val t = loadAll().first { it.id == "manual_car" }
        val e = Design.evaluate(t, emptyMap(), "wood")
        val text = PatentDraft.draft(e, Logo("logo.png", 15.0, 15.0))
        assertTrue(text.contains(PatentDraft.DISCLAIMER))
        assertTrue(text.contains("CLAIMS"))
        assertTrue(text.contains("ORNAMENTATION"))
        assertFalse(PatentDraft.draft(e).contains("ORNAMENTATION"))
        val dir = kotlin.io.path.createTempDirectory("toys").toFile()
        assertTrue(Exporter.patentDraft(e, dir).readText().contains(t.name))
        dir.deleteRecursively()
    }
}
