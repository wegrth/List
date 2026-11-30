package com.example.nbook.data

import com.example.nbook.data.ai.GroupResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 分组名解析单测（契约 §22.3 GroupResolver） */
class GroupResolverTest {
    private val groups = listOf(1L to "工作", 2L to "工作/学习", 3L to "生活")

    @Test
    fun blankName_returnsNull() {
        assertNull(GroupResolver.resolve(null, groups))
        assertNull(GroupResolver.resolve("   ", groups))
        assertNull(GroupResolver.resolve("", groups))
    }

    @Test
    fun emptyGroups_returnsNull() {
        assertNull(GroupResolver.resolve("工作", emptyList()))
        assertNull(GroupResolver.resolve("工作", listOf(9L to "   ")))
    }

    @Test
    fun exactMatch_ignoresCaseAndSurroundingSpaces() {
        assertEquals(1L, GroupResolver.resolve(" 工作 ", groups))
        assertEquals(3L, GroupResolver.resolve("生活", groups))
    }

    @Test
    fun partialMatch_takesLongestGroupName() {
        // "工作/学" 同时命中 "工作" 与 "工作/学习"，取分组名更长的
        assertEquals(2L, GroupResolver.resolve("工作/学", groups))
    }

    @Test
    fun caseInsensitiveMatch() {
        val english = listOf(7L to "Work")
        assertEquals(7L, GroupResolver.resolve("work", english))
        assertEquals(7L, GroupResolver.resolve("WORK", english))
    }

    @Test
    fun noMatch_returnsNull() {
        assertNull(GroupResolver.resolve("娱乐", groups))
    }
}
