package com.kgceffect.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

object Container {
    const val HOME = "home"
    const val DOCK = "dock"
    const val FOLDER = "folder"
}

object ItemType {
    const val APP = "app"
    const val FOLDER = "folder"
    const val WIDGET = "widget"
}

/**
 * One cell on the home grid, a dock slot, or an entry inside a folder.
 * For [Container.FOLDER] items, [parentId] is the folder's item id and [cellX] is the order.
 */
@Entity(tableName = "home_items")
data class HomeItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val container: String,
    val page: Int = 0,
    val cellX: Int = 0,
    val cellY: Int = 0,
    val type: String = ItemType.APP,
    val packageName: String? = null,
    val className: String? = null,
    val userSerial: Long = 0,
    val title: String? = null,
    val parentId: Long? = null,
    /** Size in grid cells. Apps and folders are 1x1; built-in widgets are larger. */
    val spanX: Int = 1,
    val spanY: Int = 1,
    /** For [ItemType.WIDGET]: which built-in widget (see WidgetKind). */
    val widgetKind: String? = null,
)

@Entity(tableName = "hidden_apps", primaryKeys = ["packageName", "className"])
data class HiddenAppEntity(val packageName: String, val className: String)

@Dao
interface LayoutDao {
    @Query("SELECT * FROM home_items ORDER BY container, page, cellY, cellX")
    fun observeItems(): Flow<List<HomeItemEntity>>

    @Query("SELECT * FROM home_items")
    suspend fun allItems(): List<HomeItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: HomeItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<HomeItemEntity>)

    @Query("SELECT * FROM home_items WHERE parentId = :folderId ORDER BY cellX")
    suspend fun folderChildren(folderId: Long): List<HomeItemEntity>

    /** After deleting an empty page, everything on later pages moves one page left. */
    @Query("UPDATE home_items SET page = page - 1 WHERE container = 'home' AND page > :page")
    suspend fun shiftPagesDown(page: Int)

    @Query("DELETE FROM home_items WHERE id = :id OR parentId = :id")
    suspend fun deleteWithChildren(id: Long)

    @Query("DELETE FROM home_items WHERE packageName = :pkg")
    suspend fun deleteByPackage(pkg: String)

    @Query("DELETE FROM home_items")
    suspend fun clearItems()

    @Query("SELECT COUNT(*) FROM home_items")
    suspend fun itemCount(): Int

    @Query("SELECT * FROM hidden_apps")
    fun observeHidden(): Flow<List<HiddenAppEntity>>

    @Query("SELECT * FROM hidden_apps")
    suspend fun allHidden(): List<HiddenAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun hide(app: HiddenAppEntity)

    @Query("DELETE FROM hidden_apps WHERE packageName = :pkg AND className = :cls")
    suspend fun unhide(pkg: String, cls: String)

    @Query("DELETE FROM hidden_apps")
    suspend fun clearHidden()
}

@Database(entities = [HomeItemEntity::class, HiddenAppEntity::class], version = 2, exportSchema = false)
abstract class LayoutDatabase : RoomDatabase() {
    abstract fun dao(): LayoutDao

    companion object {
        fun create(context: Context): LayoutDatabase =
            Room.databaseBuilder(context.applicationContext, LayoutDatabase::class.java, "kgc_layout.db")
                // Pre-release: v1 -> v2 added widget columns. The layout is simply re-seeded.
                // Replace with a real Migration before shipping to users.
                .fallbackToDestructiveMigration()
                .build()
    }
}
