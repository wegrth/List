package com.example.nbook.data.model

/** 跨天策略：顺延到今天 / 保留原日期 / 自动删除未完成历史项 */
enum class CarryOverPolicy { CARRY_OVER, KEEP_ORIGINAL, AUTO_DELETE }

/** 深色模式：跟随系统 / 亮色 / 暗色 */
enum class DarkModeOption { FOLLOW_SYSTEM, LIGHT, DARK }

/** DeepSeek 默认 baseURL（契约 §22.3） */
const val DEFAULT_AI_BASE_URL: String = "https://api.deepseek.com"

/** DeepSeek 默认模型（契约 §22.3） */
const val DEFAULT_AI_MODEL: String = "deepseek-chat"

/** 应用设置：数据库无记录时使用默认值 */
data class AppSettings(
    val carryOverPolicy: CarryOverPolicy = CarryOverPolicy.CARRY_OVER,
    val darkMode: DarkModeOption = DarkModeOption.FOLLOW_SYSTEM,
    val lastRolloverDate: String? = null,
    /** 跨天策略生效日期（YYYY-MM-DD），null = 无下限 */
    val carryOverEffectiveDate: String? = null,
    /** 「自动」页面开关，默认关闭 */
    val autoEnabled: Boolean = false,
    /** DeepSeek baseURL */
    val aiBaseUrl: String = DEFAULT_AI_BASE_URL,
    /** DeepSeek 模型名 */
    val aiModel: String = DEFAULT_AI_MODEL,
)

/** 清单列表页展示用汇总：doneCount/totalCount 为今日统计，无待办时均为 0；color 为标签色，空串 = 未设置 */
data class GroupSummary(
    val groupId: Long,
    val name: String,
    val doneCount: Int,
    val totalCount: Int,
    val color: String = "",
)

/** 把数据库里存的枚举 name 还原为枚举，脏值/空值回退默认值 */
internal fun carryOverPolicyOf(raw: String?): CarryOverPolicy =
    CarryOverPolicy.entries.firstOrNull { it.name == raw } ?: CarryOverPolicy.CARRY_OVER

internal fun darkModeOf(raw: String?): DarkModeOption =
    DarkModeOption.entries.firstOrNull { it.name == raw } ?: DarkModeOption.FOLLOW_SYSTEM
