package com.batterydoctor.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "battery_samples")
data class BatterySample(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val level: Int,
    val temperatureC: Float?,
    val voltageV: Float? = null,
    val currentNowMa: Int? = null,
    val currentAverageMa: Int? = null,
    val chargeCounterMah: Double? = null,
    val charging: Boolean,
    val screenOn: Boolean = false
)

@Dao interface BatterySampleDao {
    @Query("SELECT * FROM battery_samples ORDER BY timestamp DESC LIMIT 1000") fun recent(): Flow<List<BatterySample>>
    @Insert suspend fun insert(sample: BatterySample)
    @Query("DELETE FROM battery_samples") suspend fun clear()
}

@Database(entities = [BatterySample::class], version = 3, exportSchema = false)
abstract class UsageDatabase : RoomDatabase() { abstract fun samples(): BatterySampleDao }
