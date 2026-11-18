package com.jvengine.chemlab

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity
data class Project(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val category: Category, val intendedUse: String, val objectives: String,
    val constraints: String, val jurisdiction: String
)

@Entity
data class Material(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val identifier: String, val supplier: String, val evidence: String
)

@Entity(
    foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"])],
    indices = [Index("projectId")]
)
data class RevisionRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long, val parentId: Long?, val createdAt: Long
)

@Entity(
    primaryKeys = ["revisionId", "materialId"],
    foreignKeys = [
        ForeignKey(entity = RevisionRow::class, parentColumns = ["id"], childColumns = ["revisionId"]),
        ForeignKey(entity = Material::class, parentColumns = ["id"], childColumns = ["materialId"])
    ],
    indices = [Index("materialId")]
)
data class IngredientRow(val revisionId: Long, val materialId: Long, val amount: String, val unit: UnitKind)

@Entity(
    foreignKeys = [
        ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"]),
        ForeignKey(entity = RevisionRow::class, parentColumns = ["id"], childColumns = ["revisionId"])
    ],
    indices = [Index("projectId"), Index("revisionId")]
)
data class LabRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long, val revisionId: Long?, val kind: RecordKind, val title: String,
    val body: String, val attachment: String?, val createdAt: Long
)

@Fts4(contentEntity = LabRecord::class)
@Entity
data class RecordIndex(val title: String, val body: String)

@Entity
data class AuditEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long, val action: AssistantAction, val status: String, val createdAt: Long
)

data class Workspace(
    val project: Project? = null,
    val revisions: List<Revision> = emptyList(),
    val records: List<LabRecord> = emptyList()
)

@Dao
interface LabDao {
    @Query("SELECT * FROM Project ORDER BY id DESC")
    fun projects(): Flow<List<Project>>

    @Query("SELECT * FROM Project WHERE id = :id")
    suspend fun project(id: Long): Project?

    @Query("SELECT * FROM Material ORDER BY name COLLATE NOCASE, id")
    fun materials(): Flow<List<Material>>

    @Query("SELECT * FROM RevisionRow WHERE projectId = :id ORDER BY id DESC")
    suspend fun revisions(id: Long): List<RevisionRow>

    @Query("SELECT * FROM IngredientRow WHERE revisionId IN (SELECT id FROM RevisionRow WHERE projectId = :id) ORDER BY materialId")
    suspend fun ingredients(id: Long): List<IngredientRow>

    @Query("SELECT * FROM LabRecord WHERE projectId = :id ORDER BY id DESC")
    suspend fun records(id: Long): List<LabRecord>

    @Query("SELECT * FROM LabRecord WHERE id = :id AND projectId = :projectId")
    suspend fun record(id: Long, projectId: Long): LabRecord?

    @Query("""
        SELECT LabRecord.* FROM LabRecord JOIN RecordIndex ON RecordIndex.rowid = LabRecord.id
        WHERE LabRecord.projectId = :id AND RecordIndex MATCH :query
        ORDER BY LabRecord.id DESC LIMIT 10
    """)
    suspend fun search(id: Long, query: String): List<LabRecord>

    @Insert suspend fun insertProject(project: Project): Long
    @Insert suspend fun insertMaterial(material: Material)
    @Insert suspend fun insertRevision(revision: RevisionRow): Long
    @Insert suspend fun insertIngredients(lines: List<IngredientRow>)
    @Insert suspend fun insertRecord(record: LabRecord)
    @Insert suspend fun insertAudit(entry: AuditEntry)
}

@Database(
    entities = [Project::class, Material::class, RevisionRow::class, IngredientRow::class,
        LabRecord::class, RecordIndex::class, AuditEntry::class],
    version = 1
)
abstract class LabDatabase : RoomDatabase() {
    abstract fun labDao(): LabDao
}
