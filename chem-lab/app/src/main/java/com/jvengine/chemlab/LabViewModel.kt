package com.jvengine.chemlab

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LabViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LabRepository(Room.databaseBuilder(application, LabDatabase::class.java, "chem-lab.db").build())
    private val resolver = application.contentResolver
    private val attachments = File(application.filesDir, "attachments")
    val projects = repository.projects.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val materials = repository.materials.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val currentWorkspace = MutableStateFlow(Workspace())
    val workspace = currentWorkspace.asStateFlow()
    private val currentMessage = MutableStateFlow<String?>(null)
    val message = currentMessage.asStateFlow()
    private val currentProposal = MutableStateFlow<Proposal?>(null)
    val proposal = currentProposal.asStateFlow()
    private val currentResult = MutableStateFlow<AssistantResult?>(null)
    val result = currentResult.asStateFlow()
    private var selectedId: Long? = null
    private var assistantJob: Job? = null

    fun clearMessage() { currentMessage.value = null }

    fun selectProject(id: Long) {
        if (selectedId != id) {
            selectedId = id
            cancelProposal()
            currentResult.value = null
            currentWorkspace.value = Workspace()
        }
        runTask { refresh(id) }
    }

    fun addProject(name: String, category: Category, intendedUse: String, objectives: String, constraints: String, jurisdiction: String) {
        runTask {
            val id = repository.addProject(Project(name = required(name), category = category,
                intendedUse = bounded(intendedUse), objectives = bounded(objectives),
                constraints = bounded(constraints), jurisdiction = bounded(jurisdiction, 200)))
            selectProject(id)
        }
    }

    fun addMaterial(name: String, identifier: String, supplier: String, evidence: String) {
        runTask {
            repository.addMaterial(Material(name = required(name), identifier = bounded(identifier, 200),
                supplier = bounded(supplier, 200), evidence = bounded(evidence)))
        }
    }

    fun saveRevision(lines: List<Ingredient>, reviewedParent: Long? = workspace.value.revisions.firstOrNull()?.id) {
        val id = workspace.value.project?.id ?: return
        runTask { repository.saveRevision(id, reviewedParent, lines); refresh(id) }
    }

    fun addRecord(kind: RecordKind, title: String, body: String, revisionId: Long? = null) {
        val id = workspace.value.project?.id ?: return
        runTask {
            require(kind != RecordKind.ATTACHMENT)
            repository.addRecord(LabRecord(projectId = id, revisionId = revisionId, kind = kind,
                title = required(title), body = bounded(body), attachment = null, createdAt = System.currentTimeMillis()))
            refresh(id)
        }
    }

    fun attach(uri: Uri, title: String, projectId: Long? = workspace.value.project?.id) {
        val id = projectId ?: return
        runTask {
            val displayTitle = required(title)
            require(uri.scheme == "content") { "Choose a file using the document picker." }
            val file = File(attachments, UUID.randomUUID().toString())
            var stored = false
            try {
                withContext(Dispatchers.IO) {
                    check(attachments.isDirectory || attachments.mkdirs())
                    checkNotNull(resolver.openInputStream(uri)).use { input ->
                        file.outputStream().use { output -> copyBounded(input, output) }
                    }
                }
                repository.addRecord(LabRecord(projectId = id, revisionId = null, kind = RecordKind.ATTACHMENT,
                    title = displayTitle, body = "", attachment = file.name, createdAt = System.currentTimeMillis()))
                stored = true
            } finally {
                if (!stored) file.delete()
            }
            refresh(id)
        }
    }

    fun exportAttachment(record: LabRecord, destination: Uri) {
        runTask {
            require(destination.scheme == "content") { "Choose an export destination using the document picker." }
            val stored = repository.record(record.id, record.projectId)
            val name = checkNotNull(stored?.attachment)
            check(UUID.fromString(name).toString() == name)
            withContext(Dispatchers.IO) {
                File(attachments, name).inputStream().use { input ->
                    checkNotNull(resolver.openOutputStream(destination, "wt")).use { output -> copyBounded(input, output) }
                }
            }
            currentMessage.value = "Attachment exported."
        }
    }

    fun propose(action: AssistantAction, query: String) {
        val id = workspace.value.project?.id ?: return
        if (assistantJob?.isActive == true) return
        if (query.length > 200) { currentMessage.value = "Search must be at most 200 characters."; return }
        currentResult.value = null
        currentProposal.value = Proposal(action, query.trim(), id)
    }

    fun approve() {
        val pending = currentProposal.value ?: return
        if (pending.projectId != selectedId || assistantJob?.isActive == true) return
        currentProposal.value = null
        assistantJob = runTask {
            val answer = repository.execute(pending)
            if (selectedId == pending.projectId) currentResult.value = answer
        }
    }

    fun cancelProposal() {
        currentProposal.value = null
        assistantJob?.cancel()
    }

    private suspend fun refresh(id: Long) {
        val updated = repository.workspace(id)
        if (id == selectedId) currentWorkspace.value = updated
    }

    private fun runTask(action: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            action()
        } catch (error: CancellationException) {
            throw error
        } catch (error: IllegalArgumentException) {
            currentMessage.value = error.message ?: "Check the entered values."
        } catch (_: Exception) {
            currentMessage.value = "The operation could not be completed. Check the selection and available storage."
        }
    }

    private fun required(text: String) = bounded(text, 200).also { require(it.isNotBlank()) { "Enter a name or title." } }

    private fun bounded(text: String, limit: Int = 10_000): String = text.trim().also {
        require(it.length <= limit) { "Text must be at most $limit characters." }
    }

    private fun copyBounded(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            require(total <= 25L * 1024 * 1024) { "Attachments must be 25 MiB or smaller." }
            output.write(buffer, 0, read)
        }
    }
}
