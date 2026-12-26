package com.example.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prompt: String,
    val originalPrompt: String,
    val mode: String,
    val imagePath: String?,
    val timestamp: Long = System.currentTimeMillis(),
    val modelLocalPath: String? = null,
    val providerTaskId: String? = null,
    val cloudStoragePath: String? = null,
    val cloudAssetId: String? = null
)

@Dao
interface AssetDao {
    @Query("SELECT * FROM assets ORDER BY timestamp DESC")
    fun getAllAssets(): Flow<List<AssetEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAsset(asset: AssetEntity): Long
    @Query("DELETE FROM assets WHERE id = :id")
    suspend fun deleteAssetById(id: Long)
    @Query("DELETE FROM assets")
    suspend fun clearAllAssets()
}

@Database(entities = [AssetEntity::class], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun assetDao(): AssetDao
    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE assets ADD COLUMN modelLocalPath TEXT")
                db.execSQL("ALTER TABLE assets ADD COLUMN providerTaskId TEXT")
                db.execSQL("ALTER TABLE assets ADD COLUMN cloudStoragePath TEXT")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE assets ADD COLUMN cloudAssetId TEXT")
            }
        }
    }
}
