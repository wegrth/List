package com.example.nbook.data

import com.example.nbook.data.model.GroupColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 分组标签颜色纯函数单测（契约 §21.2） */
class GroupColorsTest {

    @Test
    fun validColor_returnedAsIs() {
        assertEquals("#5B8FF5", GroupColors.resolve("#5B8FF5", 3))
        assertEquals("#aabbcc", GroupColors.resolve("#aabbcc", 0))
    }

    @Test
    fun emptyColor_usesPaletteByIndex() {
        assertEquals(GroupColors.PALETTE[0], GroupColors.resolve("", 0))
        assertEquals(GroupColors.PALETTE[3], GroupColors.resolve("", 3))
    }

    @Test
    fun index_wrapsAroundPalette() {
        val size = GroupColors.PALETTE.size
        assertEquals(GroupColors.PALETTE[0], GroupColors.resolve("", size))
        assertEquals(GroupColors.PALETTE[1], GroupColors.resolve("", size + 1))
        assertEquals(GroupColors.PALETTE[size - 1], GroupColors.resolve("", -1))
    }

    @Test
    fun invalidColor_fallsBackToPalette() {
        assertEquals(GroupColors.PALETTE[2], GroupColors.resolve("#12345", 2))
        assertEquals(GroupColors.PALETTE[5], GroupColors.resolve("#GGGGGG", 5))
        assertEquals(GroupColors.PALETTE[0], GroupColors.resolve("1234567", 0))
        assertEquals(GroupColors.PALETTE[1], GroupColors.resolve("#1234567", 1))
    }

    @Test
    fun paletteHasEightValidHexColors() {
        assertEquals(8, GroupColors.PALETTE.size)
        assertEquals(8, GroupColors.PALETTE.toSet().size)
        val regex = Regex("^#[0-9A-F]{6}$")
        GroupColors.PALETTE.forEach { color -> assertTrue(color, regex.matches(color)) }
    }

    @Test
    fun isValidColor_acceptsEmptyAndHex_rejectsOthers() {
        assertTrue(GroupColors.isValidColor(""))
        assertTrue(GroupColors.isValidColor("#5B8FF5"))
        assertTrue(GroupColors.isValidColor("#abcdef"))
        assertFalse(GroupColors.isValidColor("#12345"))
        assertFalse(GroupColors.isValidColor("#1234567"))
        assertFalse(GroupColors.isValidColor("5B8FF5"))
        assertFalse(GroupColors.isValidColor("#GGGGGG"))
    }
}
