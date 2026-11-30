package com.example.nbook.data

import android.content.Context
import com.example.nbook.data.repository.GroupRepository
import com.example.nbook.data.repository.ModuleRepository
import com.example.nbook.data.repository.MustDoRepository
import com.example.nbook.data.repository.ReminderRepository
import com.example.nbook.data.repository.SettingsRepository
import com.example.nbook.data.repository.TodoRepository
import com.example.nbook.data.rollover.CarryOverEngine

/** 依赖容器：集中构造数据库、仓储与跨天引擎 */
class AppContainer(context: Context) {
    val database: NBookDatabase = NBookDatabase.get(context)
    val todoRepository: TodoRepository = TodoRepository(database, database.todoDao(), database.todoDayCompletionDao())
    val groupRepository: GroupRepository = GroupRepository(database.groupDao(), todoRepository)
    val settingsRepository: SettingsRepository = SettingsRepository(database.settingDao())
    val moduleRepository: ModuleRepository = ModuleRepository(database.moduleDao())
    val reminderRepository: ReminderRepository = ReminderRepository(database.reminderDao())
    val mustDoRepository: MustDoRepository = MustDoRepository(database.mustDoDao())
    val carryOverEngine: CarryOverEngine = CarryOverEngine(database, database.todoDao(), settingsRepository)
}
