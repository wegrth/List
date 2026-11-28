package com.example.nbook.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.nbook.data.entity.MustDoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MustDoDao {
    @Query("SELECT * FROM must_do ORDER BY weekday ASC, timeOfDay ASC, id ASC")
    fun observeAll(): Flow<List<MustDoEntity>>

    @Query("SELECT * FROM must_do WHERE weekday = :weekday ORDER BY timeOfDay ASC, id ASC")
    fun observeByWeekday(weekday: Int): Flow<List<MustDoEntity>>

    @Query("SELECT * FROM must_do WHERE enabled = 1 ORDER BY weekday ASC, timeOfDay ASC, id ASC")
    fun observeEnabled(): Flow<List<MustDoEntity>>

    @Insert
    suspend fun insert(item: MustDoEntity): Long

    @Query("DELETE FROM must_do WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE must_do SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    /** 编辑必做项定义（内容/星期/时刻）；跨周生效 = 定义级修改 */
    @Query("UPDATE must_do SET weekday = :weekday, content = :content, timeOfDay = :timeOfDay WHERE id = :id")
    suspend fun update(id: Long, weekday: Int, content: String, timeOfDay: String)

    @Query("SELECT * FROM must_do ORDER BY weekday ASC, timeOfDay ASC, id ASC")
    suspend fun getAllOnce(): List<MustDoEntity>
}
