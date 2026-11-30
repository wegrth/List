package com.example.nbook.data.model

/**
 * 分组标签颜色（契约 §21.2）：8 色默认调色板 + 兜底解析。
 * 纯函数、无 Android 依赖，可 JVM 单测。
 */
object GroupColors {
    /** 默认调色板（8 色，#RRGGBB 大写） */
    val PALETTE: List<String> = listOf(
        "#5B8FF5", "#8687E7", "#FFA500", "#4CD964",
        "#FF6B6B", "#00C2C7", "#F06292", "#9E9E9E",
    )

    /** 颜色是否合法：空串（未设置）或严格 #RRGGBB（# + 6 位十六进制，大小写均可） */
    fun isValidColor(color: String): Boolean {
        if (color.isEmpty()) return true
        if (color.length != 7 || color[0] != '#') return false
        return color.substring(1).all { it.isHexDigit() }
    }

    /** 展示色：合法且非空直接返回；否则按 index 从调色板循环取色（负 index 也安全） */
    fun resolve(color: String, index: Int): String {
        if (color.isNotEmpty() && isValidColor(color)) return color
        val size = PALETTE.size
        val slot = ((index % size) + size) % size
        return PALETTE[slot]
    }

    private fun Char.isHexDigit(): Boolean =
        this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}
