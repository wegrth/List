package com.example.nbook.export

import android.graphics.Bitmap
import android.net.Uri

/**
 * 单条导出项：文案 + 是否已完成 + 备注 + 标题后缀小标签。
 * @param subtitle 标题后缀，如周期任务区间「（11.26–01.14）」；空串表示无后缀（默认，旧构造源码兼容）。
 */
data class ExportItem(
    val text: String,
    val done: Boolean,
    val note: String = "",
    val subtitle: String = "",
)

/** 一个日期分节 = 一个日期 + 该日条目（今日 / 全部导出用）。 */
data class ExportSection(val dateText: String, val items: List<ExportItem>)

/** 一个清单分组 = 一个清单名 + 该清单全部条目（多选合并导出用）。 */
data class ExportGroup(val title: String, val items: List<ExportItem>)

/** 导出内容：Days=按日期分节；Groups=按清单分组（多选合并）。 */
sealed interface ExportContent {
    /** 今日 / 全部导出（按日期分节）。 */
    data class Days(val sections: List<ExportSection>) : ExportContent

    /** 多选合并导出（按清单分组）。 */
    data class Groups(val groups: List<ExportGroup>) : ExportContent
}

/** 导出请求：标题、内容、页脚文案。 */
data class ExportRequest(
    val title: String,          // Days：清单名；Groups："全部清单"
    val content: ExportContent, // 分节 / 分组内容
    val footerText: String,
)

/** 导出模式：TODAY=今日单节，ALL=全部日期多节，MERGED=多选清单合并；只影响输出文件名前缀。 */
enum class ExportMode { TODAY, ALL, MERGED }

/** 导出结果。 */
sealed interface ExportResult {
    /** 成功：可预览的 Bitmap + 相册 Uri。 */
    data class Success(val uri: Uri, val bitmap: Bitmap) : ExportResult

    /** 条目总数为 0：不生成图片。 */
    data object Empty : ExportResult

    /** API<=28 且无写存储权限。 */
    data object PermissionRequired : ExportResult

    /** 任意异常（渲染/写盘）。 */
    data class Failure(val message: String, val cause: Throwable? = null) : ExportResult
}
