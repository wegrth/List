package com.example.nbook.data.ai

/**
 * 分组名解析（契约 §22.3）：把 AI 给的「分组名」映射到已有分组的 id。
 * 规则：trim + 忽略大小写；
 *  1) 空分组列表 → null；
 *  2) groupName 精确匹配 → id；
 *  3) groupName 包含匹配（双向：分组名包含目标，或目标包含分组名）→ 取分组名最长的 id；
 *  4) groupName 为空或未命中时，用 title 是否包含分组名兜底（取最长分组名）；
 *  5) 仍未命中 → null（UI 落「其他」分组）。
 */
object GroupResolver {
    /** 兼容旧签名：只按 groupName 解析（title 视为空，不做兜底） */
    fun resolve(groupName: String?, groups: List<Pair<Long, String>>): Long? =
        resolve(groupName, "", groups)

    /**
     * 新签名：groupName 优先，未命中时用 title 是否包含分组名兜底。
     * @param title 待办标题（用于「数学作业」→ 数学分组 这类兜底）
     */
    fun resolve(groupName: String?, title: String, groups: List<Pair<Long, String>>): Long? {
        val normalized = groups.map { it.first to it.second.trim() }.filter { it.second.isNotEmpty() }
        if (normalized.isEmpty()) return null

        val target = groupName.orEmpty().trim()
        if (target.isNotEmpty()) {
            // 1) 精确匹配
            normalized.firstOrNull { it.second.equals(target, ignoreCase = true) }?.let { return it.first }
            // 2) 包含匹配，取分组名最长者（同长取先出现者，保证稳定）
            normalized
                .filter { it.second.contains(target, ignoreCase = true) || target.contains(it.second, ignoreCase = true) }
                .maxByOrNull { it.second.length }
                ?.let { return it.first }
        }

        // 3) title 兜底：标题里出现了分组名（取最长，忽略大小写）
        val titleText = title.trim()
        if (titleText.isEmpty()) return null
        return normalized
            .filter { titleText.contains(it.second, ignoreCase = true) }
            .maxByOrNull { it.second.length }
            ?.first
    }
}
