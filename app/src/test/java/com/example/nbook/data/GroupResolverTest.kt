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

    @Test
    fun emptyGroupName_fallsBackToTitleContainingGroupName() {
        // groupName 缺失（null / 空串）时，按标题里出现的分组名兜底
        assertEquals(3L, GroupResolver.resolve(null, "买生活用品", groups))
        assertEquals(3L, GroupResolver.resolve("   ", "买生活用品", groups))
    }

    @Test
    fun unmatchedGroupName_fallsBackToTitleContainingGroupName() {
        val mathGroups = listOf(4L to "数学", 5L to "数学/高数", 6L to "英语")
        // groupName 编造（未命中）→ 用标题兜底：标题含「数学」；「数学/高数」未出现在标题里，取命中里的最长
        assertEquals(4L, GroupResolver.resolve("随便分组", "做数学作业", mathGroups))
    }

    @Test
    fun noMatchInGroupNameNorTitle_returnsNull() {
        assertNull(GroupResolver.resolve("不存在", "随便写写", groups))
        assertNull(GroupResolver.resolve(null, "", groups))
    }
}
