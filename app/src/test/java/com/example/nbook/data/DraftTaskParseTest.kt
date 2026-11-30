package com.example.nbook.data

import com.example.nbook.data.ai.DeepSeekClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** parseTasks 容错单测（契约 §22.3，使用 org.json） */
class DraftTaskParseTest {

    @Test
    fun parsesValidTasks() {
        val json = "{\"tasks\":[{\"title\":\"买牛奶\",\"group\":\"生活\",\"priority\":2},{\"title\":\"写周报\",\"priority\":3}]}"
        val tasks = DeepSeekClient.parseTasks(json)
        assertEquals(2, tasks.size)
        assertEquals("买牛奶", tasks[0].title)
        assertEquals("生活", tasks[0].groupName)
        assertEquals(2, tasks[0].priority)
        assertEquals("写周报", tasks[1].title)
        assertNull(tasks[1].groupName)
        assertEquals(3, tasks[1].priority)
    }

    @Test
    fun ignoresTextOutsideJsonObject() {
        val json = "好的，结果如下：{\"tasks\":[{\"title\":\"倒垃圾\"}]}"
        val tasks = DeepSeekClient.parseTasks(json)
        assertEquals(1, tasks.size)
        assertEquals("倒垃圾", tasks[0].title)
    }

    @Test
    fun missingFields_useDefaultsAndTrim() {
        val json = "{\"tasks\":[{\"title\":\" 跑步  \"}]}"
        val tasks = DeepSeekClient.parseTasks(json)
        assertEquals(1, tasks.size)
        assertEquals("跑步", tasks[0].title)
        assertNull(tasks[0].groupName)
        assertEquals(0, tasks[0].priority)
    }

    @Test
    fun priorityIsClampedAndBlankTitleSkipped() {
        val json = "{\"tasks\":[{\"title\":\"高\",\"priority\":9},{\"title\":\"低\",\"priority\":-2},{\"title\":\"   \"},{\"priority\":1}]}"
        val tasks = DeepSeekClient.parseTasks(json)
        assertEquals(2, tasks.size)
        assertEquals(3, tasks[0].priority)
        assertEquals(0, tasks[1].priority)
    }

    @Test
    fun malformedJson_returnsEmptyList() {
        assertTrue(DeepSeekClient.parseTasks("不是 JSON").isEmpty())
        assertTrue(DeepSeekClient.parseTasks("{\"tasks\":\"oops\"}").isEmpty())
        assertTrue(DeepSeekClient.parseTasks("").isEmpty())
    }

    @Test
    fun longTitle_isTrimmedTo20Chars() {
        val longTitle = "一二三四五六七八九十一二三四五六七八九十超出"
        val json = "{\"tasks\":[{\"title\":\"" + longTitle + "\"}]}"
        val tasks = DeepSeekClient.parseTasks(json)
        assertEquals(20, tasks[0].title.length)
    }
}
