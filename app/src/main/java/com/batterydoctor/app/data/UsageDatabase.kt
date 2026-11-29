package com.batterydoctor.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "battery_samples")
data class BatterySample(@PrimaryKey(autoGenerate = true) val id: Long = 0, val timestamp: Long, val level: Int, val temperatureC: Float?, val charging: Boolean, val screenOn: Boolean = false)

@Dao interface BatterySampleDao {
    @Query("SELECT * FROM battery_samples ORDER BY timestamp DESC LIMIT 168") fun recent(): Flow<List<BatterySample>>
    @Insert suspend fun insert(sample: BatterySample)
}

@Database(entities = [BatterySample::class], version = 2, exportSchema = false)
abstract class UsageDatabase : RoomDatabase() { abstract fun samples(): BatterySampleDao }
