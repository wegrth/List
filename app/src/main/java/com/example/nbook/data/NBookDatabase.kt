package com.example.nbook.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.nbook.data.dao.GroupDao
import com.example.nbook.data.dao.ModuleDao
import com.example.nbook.data.dao.MustDoDao
import com.example.nbook.data.dao.ReminderDao
import com.example.nbook.data.dao.SettingDao
import com.example.nbook.data.dao.TodoDao
import com.example.nbook.data.dao.TodoDayCompletionDao
import com.example.nbook.data.entity.GroupEntity
import com.example.nbook.data.entity.ModuleEntity
import com.example.nbook.data.entity.MustDoEntity
import com.example.nbook.data.entity.ReminderEntity
import com.example.nbook.data.entity.SettingEntity
import com.example.nbook.data.entity.TodoDayCompletionEntity
import com.example.nbook.data.entity.TodoEntity

/** 应用唯一数据库；进程内单例，避免重复创建连接池 */
@Database(
    entities = [
        GroupEntity::class,
        TodoEntity::class,
        SettingEntity::class,
        ModuleEntity::class,
        ReminderEntity::class,
        MustDoEntity::class,
        TodoDayCompletionEntity::class,
    ],
    version = 9,
    exportSchema = false,
)
abstract class NBookDatabase : RoomDatabase() {
    abstract fun groupDao(): GroupDao
    abstract fun todoDao(): TodoDao
    abstract fun settingDao(): SettingDao
    abstract fun moduleDao(): ModuleDao
    abstract fun reminderDao(): ReminderDao
    abstract fun mustDoDao(): MustDoDao
    abstract fun todoDayCompletionDao(): TodoDayCompletionDao

    companion object {
        private const val DB_NAME = "nbook.db"

        @Volatile
        private var instance: NBookDatabase? = null

        /** v1 → v2：只 CREATE TABLE IF NOT EXISTS 三张新表 + must_do.weekday 索引 */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `modules` (`key` TEXT NOT NULL, `enabled` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`key`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `label` TEXT NOT NULL, `timeOfDay` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `must_do` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `weekday` INTEGER NOT NULL, `content` TEXT NOT NULL, `timeOfDay` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_must_do_weekday` ON `must_do` (`weekday`)"
                )
            }
        }

        /** v2 → v3：todos 增 note/durationMinutes/reminderTime/priority */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `todos` ADD COLUMN `note` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `todos` ADD COLUMN `durationMinutes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `todos` ADD COLUMN `reminderTime` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `todos` ADD COLUMN `priority` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v3 → v4：todos 增 durationDays */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `todos` ADD COLUMN `durationDays` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v4 → v5：todos 增 durationStart / durationEnd */
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `todos` ADD COLUMN `durationStart` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `todos` ADD COLUMN `durationEnd` TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * v5 → v6：新增周期任务每日完成表 todo_day_completions（FK → todos.id 级联删除，
         * (todoId, date) 唯一索引）。只建新表+索引，不动旧表。
         */
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `todo_day_completions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `todoId` INTEGER NOT NULL, `date` TEXT NOT NULL, FOREIGN KEY(`todoId`) REFERENCES `todos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_todo_day_completions_todo_date` ON `todo_day_completions` (`todoId`, `date`)"
                )
            }
        }

        /**
         * v6 → v7：纯数据修复（不改表结构，幂等），修跨天引擎误把周期任务当逾期项挪走 date 的脏数据。
         * a. 周期任务归属日必须 = durationStart；
         * b. 普通任务不应有每日完成记录；
         * c. 周期任务的完成记录必须落在 durationStart..durationEnd 内。
         */
        /** v7 → v8：分组标签颜色（契约 §21.2），NOT NULL DEFAULT ''（空串 = 未设置） */
        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `groups` ADD COLUMN `color` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v8 → v9：『自动』页面开关 + DeepSeek 配置（契约 §22.3），默认值与实体 @ColumnInfo 对齐 */
        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `autoEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `aiBaseUrl` TEXT NOT NULL DEFAULT 'https://api.deepseek.com'")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `aiModel` TEXT NOT NULL DEFAULT 'deepseek-chat'")
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `carryOverEffectiveDate` TEXT")
                db.execSQL("UPDATE todos SET date = durationStart WHERE durationStart != '' AND durationEnd != '' AND date != durationStart")
                db.execSQL("DELETE FROM todo_day_completions WHERE todoId IN (SELECT id FROM todos WHERE durationStart = '' OR durationEnd = '')")
                db.execSQL("DELETE FROM todo_day_completions WHERE todoId IN (SELECT id FROM todos WHERE durationStart != '' AND durationEnd != '') AND (date < (SELECT durationStart FROM todos t WHERE t.id = todoId) OR date > (SELECT durationEnd FROM todos t WHERE t.id = todoId))")
            }
        }

        fun get(context: Context): NBookDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NBookDatabase::class.java,
                    DB_NAME,
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .build()
                    .also { instance = it }
            }
    }
}
