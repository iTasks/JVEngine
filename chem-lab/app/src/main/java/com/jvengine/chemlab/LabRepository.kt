package com.jvengine.chemlab

import androidx.room.withTransaction

class LabRepository(private val db: LabDatabase) {
    private val dao = db.labDao()
    val projects = dao.projects()
    val materials = dao.materials()

    suspend fun addProject(project: Project) = dao.insertProject(project)
    suspend fun addMaterial(material: Material) = dao.insertMaterial(material)

    suspend fun workspace(projectId: Long): Workspace = db.withTransaction {
        val project = dao.project(projectId) ?: return@withTransaction Workspace()
        val lines = dao.ingredients(projectId).groupBy { it.revisionId }
        val revisions = dao.revisions(projectId).map { row ->
            Revision(row.id, row.projectId, row.parentId, row.createdAt, lines[row.id].orEmpty().map {
                Ingredient(it.materialId, it.amount, it.unit)
            })
        }
        Workspace(project, revisions, dao.records(projectId))
    }

    suspend fun saveRevision(projectId: Long, reviewedParent: Long?, lines: List<Ingredient>) {
        Formulation.totals(lines)
        db.withTransaction {
            val currentParent = dao.revisions(projectId).firstOrNull()?.id
            require(currentParent == reviewedParent) { "A newer revision exists. Review it before saving." }
            val id = dao.insertRevision(RevisionRow(projectId = projectId, parentId = reviewedParent,
                createdAt = System.currentTimeMillis()))
            dao.insertIngredients(lines.map { IngredientRow(id, it.materialId, it.amount, it.unit) })
        }
    }

    suspend fun addRecord(record: LabRecord) = db.withTransaction {
        require(record.revisionId == null || dao.revisions(record.projectId).any { it.id == record.revisionId }) {
            "The selected revision does not belong to this project."
        }
        require(record.kind !in setOf(RecordKind.EXPERIMENT, RecordKind.BATCH) || record.revisionId != null) {
            "Select the revision tested or used."
        }
        dao.insertRecord(record)
    }

    suspend fun record(id: Long, projectId: Long) = dao.record(id, projectId)

    suspend fun execute(proposal: Proposal): AssistantResult = db.withTransaction {
        val workspace = workspace(proposal.projectId)
        check(workspace.project != null)
        val answer = when (proposal.action) {
            AssistantAction.SEARCH -> {
                val terms = Regex("""[\p{L}\p{N}]+""").findAll(proposal.query)
                    .take(10).map { "\"${it.value}\"" }.toList()
                require(terms.isNotEmpty()) { "Enter at least one search term." }
                val hits = dao.search(proposal.projectId, terms.joinToString(" "))
                AssistantResult(if (hits.isEmpty()) "No matching project records." else
                    hits.joinToString("\n\n") { "${it.title}\n${it.body.take(400)}" },
                    hits.map { "${it.kind.label} #${it.id}: ${it.title}" })
            }
            AssistantAction.COMPARE -> {
                val (current, previous) = workspace.revisions.take(2).let { it.getOrNull(0) to it.getOrNull(1) }
                if (current == null || previous == null) AssistantResult("Save two revisions to compare.", emptyList())
                else {
                    val changes = Formulation.differences(previous.lines, current.lines)
                    AssistantResult("${changes.size} material entries changed.", listOf("Revision #${previous.id}", "Revision #${current.id}"))
                }
            }
            AssistantAction.CHECK_EVIDENCE -> {
                val evidence = workspace.records.filter { it.kind == RecordKind.SAFETY }
                AssistantResult(
                    if (evidence.isEmpty()) "No safety evidence is recorded. Obtain qualified review."
                    else "${evidence.size} evidence records found. Completeness and safety have not been verified.",
                    evidence.map { "Safety evidence #${it.id}: ${it.title}" }
                )
            }
        }
        dao.insertAudit(AuditEntry(projectId = proposal.projectId, action = proposal.action,
            status = "approved and completed", createdAt = System.currentTimeMillis()))
        answer
    }
}
