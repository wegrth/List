package com.example.nbook.export

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.content.ContextCompat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 1080px 待办清单导出图：Canvas 渲染 PNG 并保存到相册。
 * 对外 API 与 docs/接口契约.md 第 4 节逐字一致。
 */
object TodoImageExporter {

    const val IMAGE_WIDTH = 1080
    const val ALBUM_NAME = "今日清单"
    const val ALBUM_RELATIVE_PATH = "Pictures/今日清单"

    /** 文件名前缀：TODAY=今日清单，ALL=全部清单（相册目录仍是 Pictures/今日清单）。 */
    private const val FILE_PREFIX_TODAY = "今日清单"
    private const val FILE_PREFIX_ALL = "全部清单"
    private const val FILE_PREFIX_MERGED = "合并清单"

    private val FILE_NAME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.CHINA)

    /** Android 9 及以下写公共相册需要 WRITE_EXTERNAL_STORAGE 权限。 */
    fun requiresLegacyWritePermission(): Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P

    /** 只渲染不写盘；重活请由调用方放到 IO 线程。 */
    fun renderBitmap(request: ExportRequest): Bitmap = BitmapRenderer.render(request)

    /** 渲染 + 保存；渲染与写盘均在 Dispatchers.IO，异常统一转为 Failure。 */
    suspend fun export(
        context: Context,
        request: ExportRequest,
        mode: ExportMode = ExportMode.TODAY,
    ): ExportResult {
        // 内容条目总数为 0 → 不生成图片
        if (request.content.itemCount() == 0) return ExportResult.Empty
        val appContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            try {
                if (requiresLegacyWritePermission() && !hasLegacyWritePermission(appContext)) {
                    return@withContext ExportResult.PermissionRequired
                }
                val bitmap = renderBitmap(request)
                val uri = GallerySaver.save(appContext, bitmap, buildBaseFileName(mode))
                ExportResult.Success(uri, bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                ExportResult.Failure(t.message ?: "导出失败", t)
            }
        }
    }

    private fun hasLegacyWritePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED

    /** 文件名前缀（不含扩展名）：今日清单_yyyyMMdd_HHmmss / 全部清单_yyyyMMdd_HHmmss */
    private fun buildBaseFileName(mode: ExportMode): String {
        val prefix = when (mode) {
            ExportMode.TODAY -> FILE_PREFIX_TODAY
            ExportMode.ALL -> FILE_PREFIX_ALL
            ExportMode.MERGED -> FILE_PREFIX_MERGED
        }
        return prefix + "_" + LocalDateTime.now().format(FILE_NAME_FORMATTER)
    }

    /** 内容内条目总数（Days 按分节、Groups 按分组统计）。 */
    private fun ExportContent.itemCount(): Int = when (val content = this) {
        is ExportContent.Days -> content.sections.sumOf { it.items.size }
        is ExportContent.Groups -> content.groups.sumOf { it.items.size }
    }
}
