package com.example.nbook.ui.viewmodel

import android.app.Application
import com.example.nbook.NBookApplication
import com.example.nbook.R
import com.example.nbook.data.ai.DeepSeekClient
import com.example.nbook.data.ai.DraftTask
import com.example.nbook.data.ai.GroupResolver
import com.example.nbook.data.ai.WavChunkRecorder
import com.example.nbook.data.security.SecureKeyStore
import com.example.nbook.data.util.Dates
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 自动页状态机（契约 §22.4）：Idle → Recording → finishing → Idle。 */
enum class AutoPhase { IDLE, RECORDING, FINISHING }

/** 自动页 UI 状态。 */
data class AutoUiState(
    val phase: AutoPhase = AutoPhase.IDLE,
    val transcript: String = "",
    val drafts: List<DraftTask> = emptyList(),
    val error: String? = null,
    /** 一次性提示（导入条数 / 连续失败停止）。 */
    val notice: String? = null,
    /** 设置页「自动页面」开关。 */
    val autoEnabled: Boolean = false,
    /** 是否已配置 API Key（未配置时禁用录音并引导去设置）。 */
    val hasKey: Boolean = false,
)

/**
 * 自动页 ViewModel（契约 §22.4）：
 * - 录音 4 秒一段 → ASR 追加字幕；
 * - 抽取节流：距上次 ≥5s 或新增 ≥12 字；
 * - 连续 3 次 ASR 失败自动停止；
 * - 导入才写库（普通任务，不写周期字段/completion）；
 * - 关闭自动页 / 退出页面停止录音并丢弃草稿。
 */
class AutoViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as NBookApplication).container
    private val settingsRepository = container.settingsRepository
    private val todoRepository = container.todoRepository
    private val groupRepository = container.groupRepository

    private val _uiState = MutableStateFlow(AutoUiState())
    val uiState: StateFlow<AutoUiState> = _uiState.asStateFlow()

    /** baseURL / 模型（录制期间读取最新值）。 */
    private val config = combine(
        settingsRepository.observeAiBaseUrl(),
        settingsRepository.observeAiModel(),
    ) { baseUrl, model -> baseUrl to model }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "" to "")

    private var recorder: WavChunkRecorder? = null
    private var stopping = false
    /** 进行中的「识别 / 抽取」任务数：静止后 FINISHING → IDLE。 */
    private var pendingWork = 0
    private var consecutiveFailures = 0
    private var lastExtractAtMillis = 0L
    /** 上次抽取时传入的完整 transcript 快照（用于判断是否有新增内容）。 */
    private var lastExtractedText = ""
    private var draftsByTitle: MutableMap<String, DraftTask> = LinkedHashMap()

    init {
        refreshKeyState()
        viewModelScope.launch {
            settingsRepository.observeAutoEnabled().collect { enabled ->
                _uiState.update { it.copy(autoEnabled = enabled) }
                // 关闭开关：立即停止录音并丢弃草稿（契约 §22.4）
                if (!enabled) onLeavePage()
            }
        }
    }

    /** 回到页面时刷新 Key 配置态（用户可能刚在设置里保存/清除）。 */
    fun refreshKeyState() {
        val key = runCatching { SecureKeyStore.load(getApplication()) }.getOrNull()
        _uiState.update { it.copy(hasKey = !key.isNullOrBlank()) }
    }

    fun clearError() = _uiState.update { it.copy(error = null) }

    fun clearNotice() = _uiState.update { it.copy(notice = null) }

    /** 开始录音：调用前需已授权 RECORD_AUDIO 且已配置 Key。 */
    fun startRecording() {
        if (_uiState.value.phase != AutoPhase.IDLE) return
        val apiKey = runCatching { SecureKeyStore.load(getApplication()) }.getOrNull()
        if (apiKey.isNullOrBlank()) {
            _uiState.update { it.copy(error = getApplication<Application>().getString(R.string.auto_no_key)) }
            return
        }
        stopping = false
        consecutiveFailures = 0
        // 每次录音从空的字幕开始（草稿列表保留，导入仍需手动）
        lastExtractedText = ""
        lastExtractAtMillis = System.currentTimeMillis()
        val r = WavChunkRecorder()
        recorder = r
        _uiState.update {
            it.copy(
                phase = AutoPhase.RECORDING,
                transcript = "",
                error = null,
                notice = null,
            )
        }
        runCatching {
            r.start(
                onChunk = { wav -> handleChunk(wav) },
                onError = { throwable -> onRecorderError(throwable) },
            )
        }.onFailure { throwable ->
            recorder = null
            _uiState.update {
                it.copy(
                    phase = AutoPhase.IDLE,
                    error = throwable.message ?: getApplication<Application>().getString(R.string.auto_asr_failed),
                )
            }
        }
    }

    /** 停止录音：先用完整 transcript 强制补一次抽取，再等在途识别/抽取归零 → Idle。 */
    fun stopRecording() {
        val state = _uiState.value
        if (state.phase != AutoPhase.RECORDING) return
        stopping = true
        _uiState.update { it.copy(phase = AutoPhase.FINISHING) }
        runCatching { recorder?.stop() }
        recorder = null
        // 关键：本次录音的完整文本一定参与抽取（不再等下一次录音才补出来）
        val fullText = state.transcript
        val (baseUrl, model) = config.value
        val apiKey = runCatching { SecureKeyStore.load(getApplication()) }.getOrNull()
        if (fullText.isNotBlank() && fullText != lastExtractedText && !apiKey.isNullOrBlank()) {
            requestExtract(fullText, baseUrl, model, apiKey)
        }
        if (pendingWork == 0) finishStopping()
    }

    /** 退出页面 / 关闭自动页：停止录音、丢弃未导入草稿。 */
    fun onLeavePage() {
        runCatching { recorder?.stop() }
        recorder = null
        stopping = false
        pendingWork = 0
        consecutiveFailures = 0
        draftsByTitle = LinkedHashMap()
        _uiState.update {
            it.copy(
                phase = AutoPhase.IDLE,
                transcript = "",
                drafts = emptyList(),
                error = null,
                notice = null,
            )
        }
    }

    fun deleteDraft(index: Int) {
        val draft = _uiState.value.drafts.getOrNull(index) ?: return
        draftsByTitle.remove(draft.title.lowercase())
        _uiState.update { it.copy(drafts = draftsByTitle.values.toList()) }
    }

    /** 导入清单：逐条普通任务写库（date = 今天，不带周期字段/不写 completion）。 */
    fun importDrafts() {
        val drafts = _uiState.value.drafts
        if (drafts.isEmpty()) {
            _uiState.update { it.copy(notice = getApplication<Application>().getString(R.string.auto_import_none)) }
            return
        }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val groups = runCatching { groupRepository.observeSummaries(Dates.key()).first() }
                .getOrDefault(emptyList())
                .map { group -> group.groupId to group.name }
            // 兜底分组：「其他」→ 第一个 → 列表为空则先创建「其他」
            val fallbackId = GroupResolver.resolve("其他", "", groups)
                ?: groups.firstOrNull()?.first
                ?: runCatching { groupRepository.create("其他") }.getOrDefault(-1L)
            if (fallbackId <= 0L) {
                _uiState.update { it.copy(error = app.getString(R.string.auto_import_none)) }
                return@launch
            }
            var imported = 0
            drafts.forEach { draft ->
                val title = draft.title.trim()
                if (title.isEmpty()) return@forEach
                val groupId = GroupResolver.resolve(draft.groupName, draft.title, groups) ?: fallbackId
                runCatching {
                    todoRepository.add(
                        groupId = groupId,
                        content = title,
                        dateKey = Dates.key(),
                        priority = draft.priority.coerceIn(0, 3),
                    )
                }.onSuccess { imported++ }
            }
            draftsByTitle = LinkedHashMap()
            _uiState.update {
                it.copy(
                    drafts = emptyList(),
                    notice = app.getString(R.string.auto_import_done, imported),
                )
            }
        }
    }

    // ---- 录音片段处理 ----

    private fun handleChunk(wav: ByteArray) {
        val app = getApplication<Application>()
        val apiKey = runCatching { SecureKeyStore.load(app) }.getOrNull() ?: return
        val (baseUrl, model) = config.value
        pendingWork++
        viewModelScope.launch {
            try {
                val text = DeepSeekClient.transcribe(baseUrl, apiKey, wav)
                consecutiveFailures = 0
                if (text.isNotBlank()) {
                    // 用「拼接后的新 transcript」作为参数传给抽取，避免协程里再读 StateFlow 的 stale 值
                    val merged = (_uiState.value.transcript + text)
                    _uiState.update { it.copy(transcript = merged) }
                    maybeExtract(merged, baseUrl, model, apiKey)
                }
            } catch (throwable: Throwable) {
                consecutiveFailures++
                _uiState.update {
                    it.copy(error = throwable.message ?: app.getString(R.string.auto_asr_failed))
                }
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    // 连续失败：自动停止并提示（契约 §22.1）
                    stopRecording()
                    _uiState.update { it.copy(notice = app.getString(R.string.auto_asr_stopped)) }
                }
            } finally {
                pendingWork--
                if (stopping && pendingWork == 0) finishStopping()
            }
        }
    }

    /**
     * 抽取节流：距上次 ≥8s 或新增 ≥30 字且本次有新增才调 extractTodos（省 chat token）。
     * 传入的是明确的 transcript 快照，不从 StateFlow 再读。
     */
    private fun maybeExtract(transcript: String, baseUrl: String, model: String, apiKey: String) {
        val newChars = transcript.length - lastExtractedText.length
        if (newChars <= 0) return
        val now = System.currentTimeMillis()
        if (now - lastExtractAtMillis < EXTRACT_MIN_INTERVAL_MILLIS && newChars < EXTRACT_MIN_NEW_CHARS) return
        requestExtract(transcript, baseUrl, model, apiKey)
    }

    /** 发起一次抽取（计数在途，停止时用它判断是否还有未完成工作）。 */
    private fun requestExtract(transcript: String, baseUrl: String, model: String, apiKey: String) {
        if (transcript.isBlank()) return
        lastExtractedText = transcript
        lastExtractAtMillis = System.currentTimeMillis()
        pendingWork++
        viewModelScope.launch {
            try {
                val drafts = DeepSeekClient.extractTodos(
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    model = model,
                    transcript = transcript.takeLast(MAX_EXTRACT_CHARS),
                    groupNames = groupNames(),
                )
                mergeDrafts(drafts)
            } catch (throwable: Throwable) {
                _uiState.update {
                    it.copy(
                        error = throwable.message
                            ?: getApplication<Application>().getString(R.string.auto_extract_failed),
                    )
                }
            } finally {
                pendingWork--
                if (stopping && pendingWork == 0) finishStopping()
            }
        }
    }

    /** 已有分组名（作为抽取提示，提高分组命中率）。 */
    private suspend fun groupNames(): List<String> = runCatching {
        groupRepository.observeSummaries(Dates.key()).first().map { it.name }
    }.getOrDefault(emptyList())

    /** 合并草稿：按 title（忽略大小写）去重，保留最新 groupName / priority。 */
    private fun mergeDrafts(incoming: List<DraftTask>) {
        val merged = LinkedHashMap(draftsByTitle)
        incoming.forEach { draft ->
            val title = draft.title.trim()
            if (title.isEmpty()) return@forEach
            val key = title.lowercase()
            val previous = merged[key]
            merged[key] = DraftTask(
                title = title,
                groupName = draft.groupName ?: previous?.groupName,
                priority = if (draft.priority != 0) draft.priority else previous?.priority ?: 0,
            )
        }
        draftsByTitle = merged
        _uiState.update { it.copy(drafts = merged.values.toList()) }
    }

    private fun onRecorderError(throwable: Throwable) {
        if (_uiState.value.phase != AutoPhase.RECORDING) return
        stopping = true
        _uiState.update {
            it.copy(
                phase = AutoPhase.FINISHING,
                error = throwable.message
                    ?: getApplication<Application>().getString(R.string.auto_asr_failed),
            )
        }
        runCatching { recorder?.stop() }
        recorder = null
        if (pendingWork == 0) finishStopping()
    }

    private fun finishStopping() {
        stopping = false
        _uiState.update {
            if (it.phase == AutoPhase.FINISHING) it.copy(phase = AutoPhase.IDLE) else it
        }
    }

    override fun onCleared() {
        onLeavePage()
        super.onCleared()
    }

    private companion object {
        const val MAX_CONSECUTIVE_FAILURES = 3
        const val EXTRACT_MIN_INTERVAL_MILLIS = 8_000L
        const val EXTRACT_MIN_NEW_CHARS = 30
        /** 抽取只传最近 800 字（省 chat token）。 */
        const val MAX_EXTRACT_CHARS = 800
    }
}
