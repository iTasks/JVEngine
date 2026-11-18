package com.jvengine.chemlab

import android.content.ActivityNotFoundException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    private val model by viewModels<LabViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) {
                    darkColorScheme()
                } else {
                    lightColorScheme()
                },
            ) {
                LabApp(model)
            }
        }
    }
}

private enum class Destination(val label: String, val marker: String) {
    PROJECTS("Projects", "P"),
    MATERIALS("Materials", "M"),
    WORKSPACE("Workspace", "W"),
    ASSISTANT("Assistant", "A"),
    ABOUT("About", "i"),
}

private enum class ProjectTab(val label: String) {
    OVERVIEW("Overview"), REVISIONS("Revisions"), RECORDS("Records")
}

@Composable
private fun LabApp(model: LabViewModel) {
    val projects by model.projects.collectAsStateWithLifecycle()
    val materials by model.materials.collectAsStateWithLifecycle()
    val workspace by model.workspace.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val proposal by model.proposal.collectAsStateWithLifecycle()
    val result by model.result.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var destination by rememberSaveable { mutableStateOf(Destination.PROJECTS) }
    var requestedProjectId by remember { mutableStateOf<Long?>(null) }
    var fileNotice by rememberSaveable { mutableStateOf<String?>(null) }
    var importProjectId by rememberSaveable { mutableStateOf<Long?>(null) }
    var importTitle by rememberSaveable { mutableStateOf("") }
    var exportProjectId by rememberSaveable { mutableStateOf<Long?>(null) }
    var exportRecordId by rememberSaveable { mutableStateOf<Long?>(null) }
    val project = workspace.project
    val switching = requestedProjectId != null && requestedProjectId != project?.id

    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val capturedProjectId = importProjectId
            val capturedTitle = importTitle
            if (capturedProjectId != null && model.workspace.value.project?.id == capturedProjectId) {
                model.attach(uri, capturedTitle, capturedProjectId)
            } else {
                fileNotice = "The selected project is no longer open. No attachment was added."
            }
        }
        importProjectId = null
        importTitle = ""
    }
    val exportFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            val current = model.workspace.value
            val record = current.records.firstOrNull {
                it.id == exportRecordId && it.projectId == exportProjectId && it.attachment != null
            }
            if (record != null && current.project?.id == record.projectId) {
                model.exportAttachment(record, uri)
            } else {
                fileNotice = "The attachment is no longer in the open project. No data was exported."
            }
        }
        exportProjectId = null
        exportRecordId = null
    }

    LaunchedEffect(message) {
        message?.let {
            if (switching) requestedProjectId = null
            snackbar.showSnackbar(it, withDismissAction = true)
            model.clearMessage()
        }
    }
    LaunchedEffect(project?.id, requestedProjectId) {
        if (project?.id == requestedProjectId && requestedProjectId != null) requestedProjectId = null
    }

    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 720.dp
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = {
                    if (!wide) {
                        NavigationBar {
                            Destination.entries.forEach { item ->
                                NavigationBarItem(
                                    selected = destination == item,
                                    onClick = { destination = item },
                                    icon = { DestinationMarker(item) },
                                    label = { Text(item.label) },
                                )
                            }
                        }
                    }
                },
            ) { padding ->
                Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                    if (wide) {
                        NavigationRail {
                            Destination.entries.forEach { item ->
                                NavigationRailItem(
                                    selected = destination == item,
                                    onClick = { destination = item },
                                    icon = { DestinationMarker(item) },
                                    label = { Text(item.label) },
                                )
                            }
                        }
                    }
                    Box(
                        Modifier.weight(1f).fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(Modifier.widthIn(max = 920.dp).fillMaxSize()) {
                            when (destination) {
                                Destination.PROJECTS -> ProjectsScreen(projects, project?.id, model) {
                                    requestedProjectId = it.takeUnless { id -> id == project?.id }
                                    model.selectProject(it)
                                    destination = Destination.WORKSPACE
                                }
                                Destination.MATERIALS -> MaterialsScreen(materials, model)
                                Destination.WORKSPACE, Destination.ASSISTANT -> when {
                                    switching -> Page(destination.label) { Text("Opening project…") }
                                    project == null -> Page(destination.label) {
                                        Text("Open a project to continue.")
                                        Button(onClick = { destination = Destination.PROJECTS }) {
                                            Text("Go to projects")
                                        }
                                    }
                                    else -> key(project.id) {
                                        if (destination == Destination.WORKSPACE) {
                                            WorkspaceScreen(
                                                project, workspace, materials, model,
                                                importAttachment = { title ->
                                                    importProjectId = project.id
                                                    importTitle = title
                                                    try {
                                                        importFile.launch(arrayOf("*/*"))
                                                    } catch (_: ActivityNotFoundException) {
                                                        importProjectId = null
                                                        importTitle = ""
                                                        fileNotice = "No system document picker is available."
                                                    }
                                                },
                                                exportAttachment = { record ->
                                                    exportProjectId = project.id
                                                    exportRecordId = record.id
                                                    try {
                                                        exportFile.launch(exportName(record))
                                                    } catch (_: ActivityNotFoundException) {
                                                        exportProjectId = null
                                                        exportRecordId = null
                                                        fileNotice = "No system save dialog is available."
                                                    }
                                                },
                                            )
                                        } else {
                                            AssistantScreen(project, result, model)
                                        }
                                    }
                                }
                                Destination.ABOUT -> AboutScreen()
                            }
                        }
                    }
                }
            }
        }
    }

    proposal?.takeIf { !switching && it.projectId == project?.id }?.let { pending ->
        ReviewDialog(
            title = "Run local assistant?",
            confirmLabel = "Run locally",
            onDismiss = model::cancelProposal,
            onConfirm = model::approve,
        ) {
            Detail("Project", project?.name.orEmpty())
            Detail("Action", pending.action.label)
            if (pending.action == AssistantAction.SEARCH) Detail("Search text", pending.query)
            Text("This reads the selected project's local data. It does not send anything or change records.")
        }
    }
    fileNotice?.let { notice ->
        AlertDialog(
            onDismissRequest = { fileNotice = null },
            title = { Text("Attachment not copied") },
            text = { Text(notice) },
            confirmButton = { TextButton(onClick = { fileNotice = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun DestinationMarker(destination: Destination) {
    Text(destination.marker, Modifier.clearAndSetSemantics {})
}

@Composable
private fun ProjectsScreen(
    projects: List<Project>,
    selectedId: Long?,
    model: LabViewModel,
    open: (Long) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = pagePadding, verticalArrangement = spaced) {
        item {
            Heading("Projects")
            Text("Organize your work and keep documentation on this device.")
            Button(onClick = { adding = true }) { Text("New project") }
        }
        if (projects.isEmpty()) item { Text("No projects yet. Create a project to get started.") }
        items(projects, key = { it.id }) { project ->
            EntryCard {
                Heading(project.name, small = true)
                Text(project.category.label + if (project.id == selectedId) " • Current project" else "")
                if (project.intendedUse.isNotBlank()) Text(project.intendedUse)
                OutlinedButton(onClick = { open(project.id) }) { Text("Open ${project.name}") }
            }
        }
    }
    if (adding) {
        var name by rememberSaveable { mutableStateOf("") }
        var category by rememberSaveable { mutableStateOf(Category.PERFUME) }
        var intendedUse by rememberSaveable { mutableStateOf("") }
        var objectives by rememberSaveable { mutableStateOf("") }
        var constraints by rememberSaveable { mutableStateOf("") }
        var jurisdiction by rememberSaveable { mutableStateOf("") }
        ReviewDialog(
            title = "New project",
            confirmLabel = "Create project",
            enabled = isTitle(name),
            onDismiss = { adding = false },
            onConfirm = {
                model.addProject(name.trim(), category, intendedUse.trim(), objectives.trim(),
                    constraints.trim(), jurisdiction.trim())
                adding = false
            },
        ) {
            Field("Name (required)", name, { name = it }, limit = 200)
            Picker("Category", category, Category.entries, { it.label }, { category = it })
            Field("Intended use", intendedUse, { intendedUse = it }, singleLine = false)
            Field("Objectives", objectives, { objectives = it }, singleLine = false)
            Field("Constraints", constraints, { constraints = it }, singleLine = false)
            Field("Jurisdiction", jurisdiction, { jurisdiction = it })
        }
    }
}

@Composable
private fun MaterialsScreen(materials: List<Material>, model: LabViewModel) {
    var adding by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = pagePadding, verticalArrangement = spaced) {
        item {
            Heading("Materials")
            Text("Maintain an inventory and record where your evidence came from.")
            Button(onClick = { adding = true }) { Text("New material") }
        }
        if (materials.isEmpty()) item { Text("No materials recorded yet.") }
        items(materials, key = { it.id }) { material ->
            EntryCard {
                Heading(material.name, small = true)
                Detail("Identifier", material.identifier)
                Detail("Supplier", material.supplier)
                Detail("Evidence", material.evidence)
            }
        }
    }
    if (adding) {
        var name by rememberSaveable { mutableStateOf("") }
        var identifier by rememberSaveable { mutableStateOf("") }
        var supplier by rememberSaveable { mutableStateOf("") }
        var evidence by rememberSaveable { mutableStateOf("") }
        ReviewDialog(
            title = "New material",
            confirmLabel = "Save material",
            enabled = isTitle(name),
            onDismiss = { adding = false },
            onConfirm = {
                model.addMaterial(name.trim(), identifier.trim(), supplier.trim(), evidence.trim())
                adding = false
            },
        ) {
            Field("Name (required)", name, { name = it }, limit = 200)
            Field("Identifier", identifier, { identifier = it })
            Field("Supplier", supplier, { supplier = it })
            Field("Evidence reference or notes", evidence, { evidence = it }, singleLine = false)
        }
    }
}

@Composable
private fun WorkspaceScreen(
    project: Project,
    workspace: Workspace,
    materials: List<Material>,
    model: LabViewModel,
    importAttachment: (String) -> Unit,
    exportAttachment: (LabRecord) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(ProjectTab.OVERVIEW) }
    Column {
        TabRow(selectedTabIndex = tab.ordinal) {
            ProjectTab.entries.forEach { item ->
                Tab(selected = tab == item, onClick = { tab = item }, text = { Text(item.label) })
            }
        }
        when (tab) {
            ProjectTab.OVERVIEW -> Page(project.name) {
                Text(project.category.label)
                Detail("Intended use", project.intendedUse)
                Detail("Objectives", project.objectives)
                Detail("Constraints", project.constraints)
                Detail("Jurisdiction", project.jurisdiction)
                Text("${workspace.revisions.size} revisions • ${workspace.records.size} records")
            }
            ProjectTab.REVISIONS -> RevisionsScreen(project, workspace.revisions, materials, model)
            ProjectTab.RECORDS -> RecordsScreen(project, workspace, model, importAttachment, exportAttachment)
        }
    }
}

private val ingredientSaver = listSaver<List<Ingredient>, String>(
    save = { ingredients ->
        listOf(ingredients.size.toString()) + ingredients.flatMap {
            listOf(it.materialId.toString(), it.amount, it.unit.name)
        }
    },
    restore = { saved ->
        saved.drop(1).chunked(3).map { Ingredient(it[0].toLong(), it[1], UnitKind.valueOf(it[2])) }
    },
)

@Composable
private fun RevisionsScreen(project: Project, revisions: List<Revision>, materials: List<Material>, model: LabViewModel) {
    val history = remember(revisions) { revisions.sortedByDescending { it.id } }
    val base = history.firstOrNull()
    val names = remember(materials) { materials.associate { it.id to it.name } }
    var editing by rememberSaveable(project.id, base?.id) { mutableStateOf(false) }
    var reviewing by rememberSaveable(project.id, base?.id) { mutableStateOf(false) }
    var draft by rememberSaveable(project.id, base?.id, stateSaver = ingredientSaver) {
        mutableStateOf(base?.lines.orEmpty())
    }
    val normalized = draft.map { it.copy(amount = it.amount.trim().replace(',', '.')) }
    val valid = normalized.size in 1..100 &&
        normalized.all { isPositiveAmount(it.amount) && it.materialId in names }
    val before = base?.lines.orEmpty().associateBy { it.materialId }
    val after = normalized.associateBy { it.materialId }
    val changed = before != after
    val available = materials.filter { material -> draft.none { it.materialId == material.id } }

    LazyColumn(contentPadding = pagePadding, verticalArrangement = spaced) {
        item {
            Heading("Revisions · ${project.name}")
            Text("Record quantities from your own work. Saved revisions stay in the history.")
            if (!editing) {
                Button(
                    enabled = materials.isNotEmpty(),
                    onClick = {
                        draft = base?.lines.orEmpty()
                        editing = true
                    },
                ) { Text("Draft new revision") }
                if (materials.isEmpty()) Text("Add at least one entry in Materials before drafting a revision.")
            }
        }
        if (editing) {
            items(draft, key = { "ingredient-${it.materialId}" }) { line ->
                val name = names[line.materialId] ?: "Material #${line.materialId}"
                EntryCard {
                    Heading(name, small = true)
                    Field(
                        "Amount for $name",
                        line.amount,
                        { amount -> draft = draft.map { if (it.materialId == line.materialId) it.copy(amount = amount) else it } },
                        decimal = true,
                        error = line.amount.isNotBlank() && !isPositiveAmount(line.amount.trim().replace(',', '.')),
                    )
                    Picker("Unit for $name", line.unit, UnitKind.entries, { it.label }) { unit ->
                        draft = draft.map { if (it.materialId == line.materialId) it.copy(unit = unit) else it }
                    }
                    TextButton(onClick = { draft = draft.filterNot { it.materialId == line.materialId } }) {
                        Text("Remove $name")
                    }
                }
            }
            item {
                if (available.isNotEmpty() && draft.size < 100) {
                    Picker("Add material", null, available, { "${it.name} (#${it.id})" }) {
                        draft = draft + Ingredient(it.id, "", UnitKind.GRAM)
                    }
                }
                if (!valid) Text("Add at least one material and enter positive amounts with up to 12 whole digits and 8 decimal places.")
                if (draft.size >= 100) Text("A revision can hold up to 100 materials.")
                Button(enabled = valid && changed, onClick = { reviewing = true }) { Text("Review changes") }
                TextButton(onClick = { editing = false }) { Text("Discard draft") }
            }
        }
        item { Heading("Saved revisions", small = true) }
        if (history.isEmpty()) item { Text("No revisions saved yet.") }
        items(history, key = { "revision-${it.id}" }) { revision ->
            EntryCard {
                Heading("Revision #${revision.id}", small = true)
                Text(formatDate(revision.createdAt))
                Text(revision.parentId?.let { "Based on revision #$it" } ?: "First revision")
                revision.lines.forEach { Text(describe(it, names)) }
            }
        }
    }

    if (editing && reviewing) {
        val reviewedParent = base?.id
        ReviewDialog(
            title = "Save a new revision?",
            confirmLabel = "Save revision",
            enabled = valid && changed,
            onDismiss = { reviewing = false },
            onConfirm = {
                if (model.workspace.value.project?.id == project.id) {
                    model.saveRevision(normalized, reviewedParent)
                }
                reviewing = false
            },
        ) {
            Text(reviewedParent?.let { "Comparing with revision #$it. The saved revision will not be overwritten." }
                ?: "This is the first revision. There is no previous revision to compare.")
            (before.keys + after.keys).forEach { id ->
                val old = before[id]
                val new = after[id]
                val name = names[id] ?: "Material #$id"
                when {
                    old == null && new != null -> Text("Added: ${describe(new, names)}")
                    old != null && new == null -> Text("Removed: ${describe(old, names)}")
                    old != null && new != null && old != new -> {
                        Text("Changed: $name")
                        Text("Before: ${old.amount} ${old.unit.label}")
                        Text("After: ${new.amount} ${new.unit.label}")
                    }
                    old != null -> Text("Unchanged: ${describe(old, names)}")
                    else -> Unit
                }
            }
        }
    }
}

private val decimalAmount = Regex("""[0-9]{1,12}(\.[0-9]{1,8})?""")

private fun isPositiveAmount(amount: String): Boolean =
    decimalAmount.matches(amount) &&
        (amount.toBigDecimalOrNull()?.signum() ?: 0) > 0

private fun isTitle(text: String): Boolean = text.trim().length in 1..200

private fun describe(line: Ingredient, names: Map<Long, String>): String =
    "${names[line.materialId] ?: "Material #${line.materialId}"}: ${line.amount} ${line.unit.label}"

@Composable
private fun RecordsScreen(
    project: Project,
    workspace: Workspace,
    model: LabViewModel,
    importAttachment: (String) -> Unit,
    exportAttachment: (LabRecord) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf<Long?>(null) }
    val records = remember(workspace.records) { workspace.records.sortedByDescending { it.id } }
    val revisions = remember(workspace.revisions) { workspace.revisions.map { it.id }.sortedDescending() }
    LazyColumn(contentPadding = pagePadding, verticalArrangement = spaced) {
        item {
            Heading("Records · ${project.name}")
            Text("Save experiment, safety, patent, packaging, review, marketing, or batch documentation.")
            Button(onClick = { adding = true }) { Text("New record") }
            OutlinedButton(onClick = { importing = true }) { Text("Add attachment") }
        }
        if (records.isEmpty()) item { Text("No records saved yet.") }
        items(records, key = { it.id }) { record ->
            EntryCard {
                Heading(record.title, small = true)
                Text("${record.kind.label} • ${formatDate(record.createdAt)}")
                record.revisionId?.let { Text("Revision #$it") }
                if (record.body.isNotBlank()) Text(record.body)
                if (record.attachment != null) {
                    OutlinedButton(onClick = { exporting = record.id }) {
                        Text("Export ${record.title}")
                    }
                }
            }
        }
    }

    if (adding) {
        var kind by rememberSaveable { mutableStateOf(RecordKind.SAFETY) }
        var title by rememberSaveable { mutableStateOf("") }
        var body by rememberSaveable { mutableStateOf("") }
        var revisionId by rememberSaveable { mutableStateOf<Long?>(null) }
        val revisionRequired = kind == RecordKind.EXPERIMENT || kind == RecordKind.BATCH
        val linkedRevision = revisionId?.takeIf { it in revisions }
        ReviewDialog(
            title = "New record",
            confirmLabel = "Save record",
            enabled = isTitle(title) && body.isNotBlank() && (!revisionRequired || linkedRevision != null),
            onDismiss = { adding = false },
            onConfirm = {
                if (model.workspace.value.project?.id == project.id) {
                    model.addRecord(kind, title.trim(), body.trim(), linkedRevision)
                }
                adding = false
            },
        ) {
            Picker("Record type", kind, RecordKind.entries.filterNot { it == RecordKind.ATTACHMENT }, { it.label }) {
                kind = it
            }
            Field("Title (required)", title, { title = it }, limit = 200)
            Field("Notes (required)", body, { body = it }, singleLine = false)
            if (revisions.isNotEmpty()) {
                val options = if (revisionRequired) revisions else listOf(0L) + revisions
                Picker(if (revisionRequired) "Revision (required)" else "Revision (optional)",
                    linkedRevision ?: if (revisionRequired) null else 0L, options, {
                    if (it == 0L) "No linked revision" else "Revision #$it"
                }) { revisionId = it.takeUnless { id -> id == 0L } }
            } else if (revisionRequired) {
                Text("Save a revision before adding an experiment or batch record.")
            }
        }
    }

    if (importing) {
        var title by rememberSaveable { mutableStateOf("") }
        ReviewDialog(
            title = "Add attachment",
            confirmLabel = "Choose file",
            enabled = isTitle(title),
            onDismiss = { importing = false },
            onConfirm = {
                importing = false
                importAttachment(title.trim())
            },
        ) {
            Text("Choose one file (up to 25 MiB) to copy into this project. The original is not changed.")
            Field("Attachment title (required)", title, { title = it }, limit = 200)
        }
    }

    records.firstOrNull { it.id == exporting && it.attachment != null }?.let { record ->
        ReviewDialog(
            title = "Export attachment?",
            confirmLabel = "Choose where to save",
            onDismiss = { exporting = null },
            onConfirm = {
                exporting = null
                exportAttachment(record)
            },
        ) {
            Detail("Attachment", record.title)
            Text("A copy will be written only to the location you select. To keep it on this device, choose a local folder rather than a cloud provider.")
        }
    }
}

private fun exportName(record: LabRecord): String =
    record.title.replace(Regex("""[/\\\p{Cntrl}]"""), "_").trim(' ', '.').take(100)
        .ifBlank { "attachment-${record.id}" }

@Composable
private fun AssistantScreen(project: Project, result: AssistantResult?, model: LabViewModel) {
    var action by rememberSaveable { mutableStateOf(AssistantAction.SEARCH) }
    var query by rememberSaveable { mutableStateOf("") }
    val isSearch = action == AssistantAction.SEARCH
    val validQuery = query.trim().length <= 200 && query.any { it.isLetterOrDigit() }
    Page("Assistant") {
        Detail("Project", project.name)
        Text("The assistant uses local records only. Internet search and AI-generated advice are unavailable.")
        Text("Results do not establish that a material or product is safe or meets any legal requirement.")
        Picker("Action", action, AssistantAction.entries, { it.label }) { action = it }
        if (isSearch) {
            Field("Search terms", query, { query = it }, singleLine = false, limit = 200)
        }
        Button(enabled = !isSearch || validQuery, onClick = {
            if (model.workspace.value.project?.id == project.id) {
                model.propose(action, if (isSearch) query.trim() else "")
            }
        }) { Text("Review action") }
        result?.let { response ->
            EntryCard {
                Heading("Local result", small = true)
                Text(response.text)
                Heading("Sources", small = true)
                if (response.sources.isEmpty()) Text("No sources cited.")
                response.sources.forEach { Text(it) }
            }
        }
    }
}

@Composable
private fun AboutScreen() {
    Page("About Chem Lab") {
        EntryCard {
            Heading("Offline workspace", small = true)
            Text("Projects, materials, revisions, and records are stored on this device.")
            Text("Account sync, online services, and workspace backup or restore are unavailable.")
            Text("Exporting an attachment copies just that file; it is not a workspace backup.")
        }
        EntryCard {
            Heading("Documentation only", small = true)
            Text("Chem Lab does not generate recipes, control equipment, certify safety, or determine regulatory compliance.")
        }
    }
}

private val pagePadding = PaddingValues(16.dp)
private val spaced = Arrangement.spacedBy(12.dp)

@Composable
private fun Page(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pagePadding),
        verticalArrangement = spaced,
    ) {
        Heading(title)
        content()
    }
}

@Composable
private fun Heading(text: String, small: Boolean = false) {
    Text(
        text,
        Modifier.semantics { heading() },
        style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
    )
}

@Composable
private fun EntryCard(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Text("$label: ${value.ifBlank { "Not recorded" }}")
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    singleLine: Boolean = true,
    decimal: Boolean = false,
    error: Boolean = false,
    limit: Int? = null,
) {
    val tooLong = limit != null && value.trim().length > limit
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 5,
        keyboardOptions = if (decimal) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        isError = error || tooLong,
        supportingText = if (limit == null) null else {
            { Text(if (tooLong) "Use at most $limit characters." else "Up to $limit characters") }
        },
    )
}

@Composable
private fun <T : Any> Picker(
    label: String,
    selected: T?,
    options: List<T>,
    name: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), enabled = options.isNotEmpty()) {
            Text(selected?.let { "$label: ${name(it)}" } ?: label)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(if (option == selected) "${name(option)} (selected)" else name(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun ReviewDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Heading(title) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = onConfirm, enabled = enabled) { Text(confirmLabel) } },
    )
}

private fun formatDate(epochMs: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMs))
