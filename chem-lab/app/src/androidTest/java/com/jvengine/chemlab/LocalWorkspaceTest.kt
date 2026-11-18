package com.jvengine.chemlab

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalWorkspaceTest {
    @Test fun revisionsPersistAndProjectSearchDoesNotLeakAcrossProjects() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val testDatabase = "workspace-test-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, LabDatabase::class.java, testDatabase).build()
        try {
            val project: Long
            val other: Long
            val firstRevision: Long
            open().use { db ->
                val repo = LabRepository(db)
                val seed = Project(name = "Sample", category = Category.COLOR, intendedUse = "",
                    objectives = "", constraints = "", jurisdiction = "")
                project = repo.addProject(seed)
                other = repo.addProject(seed.copy(name = "Separate project"))
                repo.addMaterial(Material(name = "Reference sample", identifier = "", supplier = "", evidence = ""))
                val line = Ingredient(1, "1", UnitKind.GRAM)
                repo.saveRevision(project, null, listOf(line))
                firstRevision = repo.workspace(project).revisions.single().id
                repo.saveRevision(project, firstRevision, listOf(line.copy(amount = "2")))
                val entry = LabRecord(projectId = project, revisionId = firstRevision,
                    kind = RecordKind.EXPERIMENT, title = "Shared keyword", body = "Original revision note",
                    attachment = null, createdAt = 1)
                repo.addRecord(entry)
                repo.addRecord(entry.copy(projectId = other, revisionId = null, kind = RecordKind.REVIEW,
                    body = "Not visible to the first project"))
            }
            open().use { db ->
                val repo = LabRepository(db)
                val workspace = repo.workspace(project)
                assertEquals(firstRevision, workspace.revisions.first().parentId)
                assertNotEquals(firstRevision, workspace.revisions.first().id)
                assertEquals(firstRevision, workspace.records.single().revisionId)
                val hits = repo.execute(Proposal(AssistantAction.SEARCH, "keyword", project))
                assertEquals(1, hits.sources.size)
                assertTrue(hits.text.contains("Original revision note"))
            }
        } finally {
            context.deleteDatabase(testDatabase)
        }
    }
}
