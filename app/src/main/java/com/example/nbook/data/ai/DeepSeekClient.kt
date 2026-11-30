package com.example.nbook.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * DeepSeek HTTP 客户端（契约 §22.3）：只用 HttpURLConnection + coroutines，不引第三方网络库。
 * - ASR：POST {base}/v1/tools/asr，multipart 字段名 file、filename chunk.wav、Content-Type audio/wav；
 * - Chat：POST {base}/v1/chat/completions，response_format = json_object、temperature 0.1、max_tokens 400（省成本、稳定）；
 * 超时 30s；非 2xx 抛 IOException("HTTP code: body 前 200 字")。
 */
object DeepSeekClient {
    private const val TIMEOUT_MS = 30_000
    private const val ERROR_BODY_LIMIT = 200
    private const val MAX_TITLE_LENGTH = 20
    private const val MAX_TRANSCRIPT_CHARS = 800
    private const val MAX_TOKENS = 400
    private const val TEMPERATURE = 0.1
    private const val ASR_PATH = "/tools/asr"
    private const val CHAT_PATH = "/chat/completions"
    private const val DEFAULT_BASE_URL = "https://api.deepseek.com"

    /** 语音转文字：上传 WAV 片段，返回识别文本（可能为空串） */
    suspend fun transcribe(baseUrl: String, apiKey: String, wav: ByteArray): String =
        withContext(Dispatchers.IO) {
            require(apiKey.isNotBlank()) { "API Key 未配置" }
            val boundary = "----nbook" + System.nanoTime()
            val body = buildAsrBody(boundary, wav)
            val connection = openConnection(endpoint(baseUrl, ASR_PATH), apiKey)
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
            try {
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
                val code = connection.responseCode
                val responseText = readBody(connection, code)
                if (code !in 200..299) throw httpError(code, responseText)
                JSONObject(responseText).optString("text", "").trim()
            } finally {
                connection.disconnect()
            }
        }

    /** 从转写文本抽取待办草稿（兼容旧签名：不带本机分组，模型可能乱猜分组） */
    suspend fun extractTodos(baseUrl: String, apiKey: String, model: String, transcript: String): List<DraftTask> =
        extractTodos(baseUrl, apiKey, model, transcript, emptyList())

    /**
     * 从转写文本抽取待办草稿（带本机分组约束）：
     * - system prompt 显式列出可用分组，要求 group 只能从中选、否则空串；
     * - temperature 0.1 / max_tokens 400 / deepseek-chat（低等级、省成本、稳定）；
     * - 只发送最近 800 字转写（截断保留尾部），避免每轮全量烧 token。
     */
    suspend fun extractTodos(
        baseUrl: String,
        apiKey: String,
        model: String,
        transcript: String,
        groupNames: List<String>,
    ): List<DraftTask> = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "API Key 未配置" }
        val transcriptTail = if (transcript.length > MAX_TRANSCRIPT_CHARS) {
            transcript.takeLast(MAX_TRANSCRIPT_CHARS)
        } else {
            transcript
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", TEMPERATURE)
            put("max_tokens", MAX_TOKENS)
            put("response_format", JSONObject().put("type", "json_object"))
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", buildSystemPrompt(groupNames)))
                put(JSONObject().put("role", "user").put("content", transcriptTail))
            })
        }.toString()
        val body = payload.toByteArray(Charsets.UTF_8)
        val connection = openConnection(endpoint(baseUrl, CHAT_PATH), apiKey)
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        try {
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val responseText = readBody(connection, code)
            if (code !in 200..299) throw httpError(code, responseText)
            val content = JSONObject(responseText)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content", "")
                .orEmpty()
            parseTasks(content)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * 解析模型返回的 JSON（可单测）：容错外层包了多余文本（取第一个 { 到最后一个 }）、
     * 缺字段（title 缺 = 跳过、group 缺/空 = null、priority 缺 = 0 并夹到 0..3）。
     */
    fun parseTasks(json: String): List<DraftTask> {
        val start = json.indexOf('{')
        val end = json.lastIndexOf('}')
        if (start < 0 || end <= start) return emptyList()
        val core = json.substring(start, end + 1)
        val array = runCatching { JSONObject(core).optJSONArray("tasks") }.getOrNull() ?: return emptyList()
        val tasks = ArrayList<DraftTask>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val title = item.optString("title", "").trim().take(MAX_TITLE_LENGTH)
            if (title.isEmpty()) continue
            val group = item.optString("group", "").trim()
            val priority = item.optInt("priority", 0).coerceIn(0, 3)
            tasks.add(DraftTask(title = title, groupName = group.ifEmpty { null }, priority = priority))
        }
        return tasks
    }

    /** 拼接接口地址：base trim + 去尾斜杠；base 以 /v1 结尾不重复拼；path 形如 /tools/asr */
    fun endpoint(baseUrl: String, path: String): String {
        var base = baseUrl.trim()
        while (base.endsWith("/")) base = base.dropLast(1)
        if (base.isEmpty()) base = DEFAULT_BASE_URL
        val suffix = if (path.startsWith("/")) path else "/" + path
        return if (base.endsWith("/v1")) base + suffix else base + "/v1" + suffix
    }

    /** 动态 system prompt：把本机分组写进约束，减少「全落其他」 */
    private fun buildSystemPrompt(groupNames: List<String>): String {
        val available = groupNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val groupRule = if (available.isEmpty()) {
            "本机没有可用分组，group 字段一律输出空字符串。"
        } else {
            "可用分组（只能从中选，不能编造）：" + available.joinToString(" / ") +
                "。group 字段必须等于其中之一，否则输出空字符串。"
        }
        return "你是待办抽取助手。只输出 JSON 对象，格式：" +
            "{\"tasks\":[{\"title\":\"不超过20字的待办标题\",\"group\":\"可选的分组名\",\"priority\":0}]}。" +
            "priority 为 0-3 的整数（3 最高）。" + groupRule +
            "只抽取用户明确说要做的事；合并同义项；没有明确待办时输出 {\"tasks\":[]}。" +
            "不要输出解释、Markdown 或代码块。"
    }

    private fun openConnection(url: String, apiKey: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            useCaches = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer " + apiKey)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "NBook-Android")
        }

    private fun buildAsrBody(boundary: String, wav: ByteArray): ByteArray {
        val head = (
            "--" + boundary + "\r\n" +
                "Content-Disposition: form-data; name=\"file\"; filename=\"chunk.wav\"" + "\r\n" +
                "Content-Type: audio/wav" + "\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)
        val tail = ("\r\n--" + boundary + "--\r\n").toByteArray(Charsets.UTF_8)
        val body = ByteArray(head.size + wav.size + tail.size)
        System.arraycopy(head, 0, body, 0, head.size)
        System.arraycopy(wav, 0, body, head.size, wav.size)
        System.arraycopy(tail, 0, body, head.size + wav.size, tail.size)
        return body
    }

    private fun readBody(connection: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun httpError(code: Int, body: String): IOException =
        IOException("HTTP " + code + ": " + body.take(ERROR_BODY_LIMIT))
}
