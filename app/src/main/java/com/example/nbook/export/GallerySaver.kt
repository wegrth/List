package com.example.nbook.export

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * 相册保存：Android 10+ 走 MediaStore（RELATIVE_PATH + IS_PENDING）；
 * Android 9 及以下写公共 Pictures 目录并通知媒体扫描。
 * 文件名 今日清单_yyyyMMdd_HHmmss.png，同名冲突追加 _1/_2。
 */
internal object GallerySaver {

    private const val MIME_PNG = "image/png"

    /** 保存 PNG，返回可用 Uri；失败抛异常，由上层转 Failure。 */
    fun save(context: Context, bitmap: Bitmap, baseName: String): Uri =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToMediaStore(context, bitmap, baseName)
        } else {
            saveToLegacyStorage(context, bitmap, baseName)
        }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToMediaStore(context: Context, bitmap: Bitmap, baseName: String): Uri {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val displayName = uniqueDisplayName(resolver, collection, baseName)

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, MIME_PNG)
            put(MediaStore.Images.Media.RELATIVE_PATH, TodoImageExporter.ALBUM_RELATIVE_PATH)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("相册创建图片条目失败")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("无法打开图片输出流")
            output.use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    throw IOException("PNG 编码失败")
                }
                stream.flush()
            }
            val publish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, publish, null, null)
            return uri
        } catch (t: Throwable) {
            // 失败时清理半成品条目，避免相册残留坏图
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun saveToLegacyStorage(context: Context, bitmap: Bitmap, baseName: String): Uri {
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val albumDir = File(picturesDir, TodoImageExporter.ALBUM_NAME)
        if (!albumDir.exists() && !albumDir.mkdirs()) {
            throw IOException("无法创建相册目录：" + albumDir.absolutePath)
        }
        val file = uniqueLegacyFile(albumDir, baseName)
        FileOutputStream(file).use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                throw IOException("PNG 编码失败")
            }
            stream.flush()
        }
        // 通知媒体库扫描，让相册立即可见
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(MIME_PNG), null)
        return Uri.fromFile(file)
    }

    /** MediaStore 内同名冲突时追加 _1/_2…（查询失败时退回原名，允许系统自行处理重名）。 */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun uniqueDisplayName(resolver: ContentResolver, collection: Uri, baseName: String): String {
        val taken = mutableSetOf<String>()
        runCatching {
            resolver.query(
                collection,
                arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
                MediaStore.Images.Media.DISPLAY_NAME + " LIKE ?",
                arrayOf(baseName + "%"),
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrEmpty()) taken.add(name)
                }
            }
        }
        var candidate = baseName + ".png"
        var index = 1
        while (taken.contains(candidate)) {
            candidate = baseName + "_" + index + ".png"
            index++
        }
        return candidate
    }

    /** 旧版存储上同名文件追加 _1/_2… */
    private fun uniqueLegacyFile(dir: File, baseName: String): File {
        var candidate = File(dir, baseName + ".png")
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, baseName + "_" + index + ".png")
            index++
        }
        return candidate
    }
}
