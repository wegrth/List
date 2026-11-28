package com.example.nbook.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.nbook.data.entity.ModuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ModuleDao {
    /** 单板块开关；无记录时不发射行，仓储层回退为 false */
    @Query("SELECT enabled FROM modules WHERE `key` = :key")
    fun observeEnabled(key: String): Flow<Boolean?>

    @Query("SELECT * FROM modules")
    fun observeAll(): Flow<List<ModuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(module: ModuleEntity)

    @Query("SELECT enabled FROM modules WHERE `key` = :key")
    suspend fun isEnabledOnce(key: String): Boolean?
}
