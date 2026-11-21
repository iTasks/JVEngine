package com.jvengine.toys.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.jvengine.toys.domain.Template
import com.jvengine.toys.domain.TemplateCodec
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_templates")
data class CustomTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val json: String,
    val createdAt: Long,
)

@Entity(tableName = "saved_designs")
data class SavedDesignEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateId: String,
    val material: String,
    val valuesJson: String,
    val createdAt: Long,
)

@Dao
interface ToyDao {
    @Query("SELECT * FROM custom_templates ORDER BY createdAt DESC")
    fun customTemplates(): Flow<List<CustomTemplateEntity>>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(entity: CustomTemplateEntity)

    @Insert
    suspend fun insertDesign(entity: SavedDesignEntity): Long

    @Query("SELECT * FROM saved_designs ORDER BY createdAt DESC")
    fun designs(): Flow<List<SavedDesignEntity>>
}

@Database(entities = [CustomTemplateEntity::class, SavedDesignEntity::class], version = 1, exportSchema = false)
abstract class ToyDatabase : RoomDatabase() {
    abstract fun toyDao(): ToyDao

    companion object {
        fun open(context: Context): ToyDatabase =
            Room.databaseBuilder(context, ToyDatabase::class.java, "jvengine_toys.db").build()
    }
}

class ToyRepository(private val context: Context, private val dao: ToyDao) {

    /** Bundled templates from the assets folder. Invalid files are reported, not silently dropped. */
    fun loadBuiltIn(): Pair<List<Template>, List<String>> {
        val errors = mutableListOf<String>()
        val templates = context.assets.list("")
            .orEmpty()
            .filter { it.endsWith(".json") }
            .sorted()
            .mapNotNull { file ->
                val text = context.assets.open(file).bufferedReader().use { it.readText() }
                runCatching { TemplateCodec.decode(text) }
                    .onFailure { errors += "$file: ${it.message}" }
                    .getOrNull()
                    ?.also { t -> TemplateCodec.validate(t).forEach { errors += "$file: $it" } }
            }
        return templates to errors
    }

    fun customTemplates(): Flow<List<CustomTemplateEntity>> = dao.customTemplates()

    suspend fun importTemplate(text: String): Template {
        val template = TemplateCodec.decode(text)
        val problems = TemplateCodec.validate(template)
        require(problems.isEmpty()) { problems.joinToString("; ") }
        dao.upsertTemplate(CustomTemplateEntity(template.id, template.name, text, System.currentTimeMillis()))
        return template
    }

    suspend fun saveDesign(templateId: String, material: String, valuesJson: String): Long =
        dao.insertDesign(SavedDesignEntity(templateId = templateId, material = material, valuesJson = valuesJson, createdAt = System.currentTimeMillis()))

    fun designs(): Flow<List<SavedDesignEntity>> = dao.designs()
}
