package com.ttsreader.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * One tab: what it shows and where it is. source is a chapter URL, the file name of an imported EPUB,
 * or empty for a new tab. scrollIndex -1 means "not scrolled yet: show the current sentence".
 */
@Entity(tableName = "tabs")
data class TabEntity(
    @PrimaryKey val id: Long,
    val kind: String,
    val source: String,
    val title: String,
    val chapter: Int = 0,
    val chunk: Int = 0,
    val charOffset: Int = 0,
    val scrollIndex: Int = -1,
    val scrollOffset: Int = 0,
)

/** Kept per source, so reopening a book in any tab, even after closing it, returns to the same place. */
@Entity(tableName = "positions")
data class PositionEntity(
    @PrimaryKey val source: String,
    val chapter: Int,
    val chunk: Int,
    val charOffset: Int,
    val updatedAt: Long,
)

@Dao
interface ReaderDao {
    @Query("SELECT * FROM tabs ORDER BY id")
    suspend fun tabs(): List<TabEntity>

    @Upsert
    suspend fun saveTab(tab: TabEntity)

    @Query("DELETE FROM tabs WHERE id = :id")
    suspend fun deleteTab(id: Long)

    @Query("SELECT * FROM positions WHERE source = :source")
    suspend fun position(source: String): PositionEntity?

    @Upsert
    suspend fun savePosition(position: PositionEntity)
}

@Database(entities = [TabEntity::class, PositionEntity::class], version = 2, exportSchema = false)
abstract class ReaderDatabase : RoomDatabase() {
    abstract fun dao(): ReaderDao
}

/** For anyone who installed an earlier build: keeps their books and places. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for ((column, default) in listOf(
            "chapter" to 0, "chunk" to 0, "charOffset" to 0, "scrollIndex" to -1, "scrollOffset" to 0,
        )) {
            db.execSQL("ALTER TABLE tabs ADD COLUMN $column INTEGER NOT NULL DEFAULT $default")
        }
        // Version 1 kept the place only by source; copy it onto the tab.
        for (column in listOf("chapter", "chunk", "charOffset")) {
            db.execSQL(
                "UPDATE tabs SET $column = " +
                    "COALESCE((SELECT $column FROM positions WHERE positions.source = tabs.source), 0)"
            )
        }
    }
}
