package com.example.nbook.data.ai

/**
 * 分组名解析（契约 §22.3）：把 AI 给的「分组名」映射到已有分组的 id。
 * 规则：trim + 忽略大小写；
 *  1) 空名 / 空分组列表 → null；
 *  2) 精确匹配 → id；
 *  3) 包含匹配（双向：分组名包含目标，或目标包含分组名）→ 取分组名最长的那个 id；
 *  4) 未命中 → null。
 * UI 侧兜底：null 时用「其他」分组，无「其他」用列表第一个，列表为空则先创建「其他」。
 */
object GroupResolver {
    fun resolve(groupName: String?, groups: List<Pair<Long, String>>): Long? {
        val target = groupName.orEmpty().trim()
        if (target.isEmpty() || groups.isEmpty()) return null
        val normalized = groups.map { it.first to it.second.trim() }.filter { it.second.isNotEmpty() }
        if (normalized.isEmpty()) return null

        // 1) 精确匹配
        normalized.firstOrNull { it.second.equals(target, ignoreCase = true) }?.let { return it.first }

        // 2) 包含匹配，取分组名最长者（同长取先出现者，保证稳定）
        return normalized
            .filter { it.second.contains(target, ignoreCase = true) || target.contains(it.second, ignoreCase = true) }
            .maxByOrNull { it.second.length }
            ?.first
    }
}
