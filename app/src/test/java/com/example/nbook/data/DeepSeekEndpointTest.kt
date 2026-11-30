package com.example.nbook.data

import com.example.nbook.data.ai.DeepSeekClient
import org.junit.Assert.assertEquals
import org.junit.Test

/** 接口地址拼接单测（契约 §22.3 endpoint） */
class DeepSeekEndpointTest {

    @Test
    fun defaultBase_appendsV1() {
        assertEquals(
            "https://api.deepseek.com/v1/tools/asr",
            DeepSeekClient.endpoint("https://api.deepseek.com", "/tools/asr"),
        )
    }

    @Test
    fun trailingSlash_isTrimmed() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            DeepSeekClient.endpoint("https://api.deepseek.com/", "/chat/completions"),
        )
    }

    @Test
    fun baseEndingWithV1_notDuplicated() {
        assertEquals(
            "https://example.com/v1/tools/asr",
            DeepSeekClient.endpoint("https://example.com/v1", "/tools/asr"),
        )
        assertEquals(
            "https://example.com/v1/chat/completions",
            DeepSeekClient.endpoint("https://example.com/v1/", "/chat/completions"),
        )
    }

    @Test
    fun pathWithoutLeadingSlash_works() {
        assertEquals(
            "https://api.deepseek.com/v1/tools/asr",
            DeepSeekClient.endpoint("https://api.deepseek.com", "tools/asr"),
        )
    }

    @Test
    fun blankBase_fallsBackToDefault() {
        assertEquals(
            "https://api.deepseek.com/v1/tools/asr",
            DeepSeekClient.endpoint("   ", "/tools/asr"),
        )
    }
}
