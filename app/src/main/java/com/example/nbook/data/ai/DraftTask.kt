package com.example.nbook.data.ai

/** AI 抽取的待办草稿（契约 §22.3）：不自动写库，用户点「导入清单」才入库 */
data class DraftTask(
    val title: String,
    val groupName: String? = null,
    val priority: Int = 0,
)
