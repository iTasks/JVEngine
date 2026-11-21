package com.jvengine.toys

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.jvengine.toys.data.ToyDatabase
import com.jvengine.toys.data.ToyRepository
import com.jvengine.toys.domain.DesignAssistant
import com.jvengine.toys.domain.Design
import com.jvengine.toys.domain.Evaluation
import com.jvengine.toys.domain.Exporter
import com.jvengine.toys.domain.Logo
import com.jvengine.toys.domain.PatentDraft
import com.jvengine.toys.domain.Template
import com.jvengine.toys.domain.TemplateCodec
import com.jvengine.toys.domain.NoLanguageModel
import com.jvengine.toys.domain.PartGeometry
import java.io.File
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var repo: ToyRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = ToyRepository(applicationContext, ToyDatabase.open(applicationContext).toyDao())
        val (builtIn, errors) = repo.loadBuiltIn()
        setContent {
            MaterialTheme {
                ToyApp(
                    builtIn = builtIn,
                    loadErrors = errors,
                    onImport = { text -> lifecycleScope.launch { runCatching { repo.importTemplate(text) } } },
                    onSaveDesign = { t, material, values ->
                        lifecycleScope.launch { repo.saveDesign(t.id, material, values.entries.joinToString(";") { "${it.key}=${it.value}" }) }
                    },
                    onExport = { e, logoSource -> exportDesign(this, e, logoSource) },
                    onPatent = { e, logoSource -> patentDesign(this, e, logoSource) },
                    onDraft = { request, base -> DesignAssistant.draft(request, base) },
                    assistant = NoLanguageModel,
                )
            }
        }
    }

    private fun exportDir(activity: Activity, e: Evaluation): File =
        File(activity.getExternalFilesDir(null), "exports/${e.template.id}_${e.material}").apply { mkdirs() }

    private fun logoFor(dir: File, logoSource: File?): Logo? {
        if (logoSource == null) return null
        logoSource.copyTo(File(dir, LOGO_NAME), overwrite = true)
        return Logo(LOGO_NAME, LOGO_SIZE_MM, LOGO_SIZE_MM)
    }

    private fun exportDesign(activity: Activity, e: Evaluation, logoSource: File?): String {
        val dir = exportDir(activity, e)
        return Exporter.export(e, dir, logoFor(dir, logoSource)).joinToString { it.name }
    }

    private fun patentDesign(activity: Activity, e: Evaluation, logoSource: File?): String {
        val dir = exportDir(activity, e)
        return Exporter.patentDraft(e, dir, logoFor(dir, logoSource)).name
    }
}

private const val LOGO_NAME = "logo.png"
private const val LOGO_SIZE_MM = 20.0

private fun saveLogo(context: android.content.Context, bitmap: Bitmap): File {
    val file = File(context.filesDir, LOGO_NAME)
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return file
}

private enum class Screen { LIBRARY, DESIGN }

@Composable
fun ToyApp(
    builtIn: List<Template>,
    loadErrors: List<String>,
    onImport: (String) -> Unit,
    onSaveDesign: (Template, String, Map<String, Double>) -> Unit,
    onExport: (Evaluation, File?) -> String,
    onPatent: (Evaluation, File?) -> String,
    onDraft: (String, Template) -> Template,
    assistant: com.jvengine.toys.domain.LanguageModel,
) {
    var screen by remember { mutableStateOf(Screen.LIBRARY) }
    var selected by remember { mutableStateOf<Template?>(null) }
    var query by remember { mutableStateOf("") }
    var importText by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    Scaffold(topBar = { TopAppBar(title = { Text("JVEngine-Toys") }) }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp).fillMaxSize()) {
            if (screen == Screen.LIBRARY) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search toys or describe one") },
                    modifier = Modifier.fillMaxWidth(),
                )
                val suggestion = if (query.isBlank()) null else DesignAssistant.bestMatch(query, builtIn)
                if (suggestion != null) Text("Best match: ${suggestion.name}", Modifier.padding(4.dp))
                if (loadErrors.isNotEmpty()) Text("Template errors: ${loadErrors.joinToString("; ")}")
                LazyColumn(Modifier.weight(1f)) {
                    items(builtIn.filter { it.name.contains(query, true) || it.category.contains(query, true) || query.isBlank() }) { t ->
                        Button(onClick = { selected = t; screen = Screen.DESIGN }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text("${t.name} (${t.category})")
                        }
                    }
                }
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    label = { Text("Paste template JSON to import") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = {
                    val valid = runCatching { TemplateCodec.decode(importText) }.getOrNull()
                    val problems = valid?.let { TemplateCodec.validate(it) } ?: listOf("not valid JSON")
                    if (problems.isEmpty()) { onImport(importText); message = "Imported" } else message = problems.joinToString("; ")
                }) { Text("Import") }
                if (message.isNotEmpty()) Text(message)
            } else {
                val t = selected ?: return@Column
                DesignScreen(
                    template = t,
                    onBack = { screen = Screen.LIBRARY },
                    onSave = { material, values -> onSaveDesign(t, material, values) },
                    onExport = onExport,
                    onPatent = onPatent,
                    onDraft = { request -> onDraft(request, t) },
                    assistant = assistant,
                )
            }
        }
    }
}

@Composable
private fun DesignScreen(
    template: Template,
    onBack: () -> Unit,
    onSave: (String, Map<String, Double>) -> Unit,
    onExport: (Evaluation, File?) -> String,
    onPatent: (Evaluation, File?) -> String,
    onDraft: (String) -> Template,
    assistant: com.jvengine.toys.domain.LanguageModel,
) {
    var material by remember(template) { mutableStateOf(template.materials.first()) }
    var values by remember(template) { mutableStateOf(template.parameters.associate { it.key to it.default }) }
    var status by remember { mutableStateOf("") }
    val context = LocalContext.current
    var logoFile by remember { mutableStateOf<File?>(null) }
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { context.contentResolver.openInputStream(it)?.use { stream -> BitmapFactory.decodeStream(stream) } }
            ?.let { logoFile = saveLogo(context, it) }
    }
    val takeLogo = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        bitmap?.let { logoFile = saveLogo(context, it) }
    }
    val evaluation = Design.evaluate(template, values, material)

    Column(Modifier.fillMaxSize()) {
        Row { Button(onClick = onBack) { Text("Back") } }
        Text(template.name, style = MaterialTheme.typography.titleLarge)
        Text(template.summary)
        Row {
            template.materials.forEach { m ->
                FilterChip(selected = m == material, onClick = { material = m }, label = { Text(m) }, modifier = Modifier.padding(end = 4.dp))
            }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(template.parameters) { p ->
                val v = values[p.key] ?: p.default
                Text("${p.label}: ${"%.1f".format(v)} ${p.unit}")
                Slider(value = v.toFloat(), valueRange = p.min.toFloat()..p.max.toFloat(),
                    onValueChange = { values = values + (p.key to it.toDouble()) })
            }
            item { PartPreview(evaluation.parts) }
            item { Text("Outputs: " + evaluation.outputs.entries.joinToString { "${it.key}=${"%.2f".format(it.value)}" }) }
            items(evaluation.checks) { c -> Text("${c.id}: ${c.status} - ${c.detail}") }
            item {
                Text("DIY: %.2f EUR, %.0f min per unit".format(evaluation.estimate.diyCostEur, evaluation.estimate.diyMinutes))
                Text("Batch of ${Design.BATCH_SIZE}: %.2f EUR per unit, %.1f min".format(evaluation.estimate.batchCostEurPerUnit, evaluation.estimate.batchMinutesPerUnit))
            }
        }
        Row {
            Button(onClick = { onSave(material, evaluation.values); status = "Saved" }) { Text("Save") }
        }
        Row {
            Button(onClick = { pickLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Logo from gallery") }
            Button(onClick = { takeLogo.launch(null) }) { Text("Logo from camera") }
            Button(onClick = { status = "Patent draft: " + onPatent(evaluation, logoFile) }) { Text("Patent draft") }
        }
        logoFile?.let { Text("Logo: ${it.name}") }
        Button(onClick = { status = "Exported: " + onExport(evaluation, logoFile) }) { Text("Export") }
        if (status.isNotEmpty()) Text(status)
        if (assistant.available) Text("On-device assistant available")
    }
}

@Composable
private fun PartPreview(parts: List<PartGeometry>) {
    Canvas(Modifier.fillMaxWidth().height(180.dp).padding(4.dp)) {
        val flat = parts.filter { it.outline.isNotEmpty() }
        val maxExtent = flat.maxOfOrNull { it.extentMm }?.takeIf { it > 0 } ?: return@Canvas
        val scale = size.width / (maxExtent * 1.2f).toFloat()
        var offsetX = 0f
        flat.forEach { part ->
            val minX = part.outline.minOf { it.x }
            val minY = part.outline.minOf { it.y }
            val path = Path()
            part.outline.forEachIndexed { i, pt ->
                val x = offsetX + ((pt.x - minX) * scale).toFloat()
                val y = ((pt.y - minY) * scale).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color = androidx.compose.ui.graphics.Color.Black, style = Stroke(width = 2f))
            offsetX += ((part.outline.maxOf { it.x } - minX) * scale).toFloat() + 16f
        }
    }
}
