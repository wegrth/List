package com.example.nbook.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nbook.R
import com.example.nbook.data.ai.DraftTask
import com.example.nbook.ui.components.NBookAlertDialog
import com.example.nbook.ui.components.NBookIcons
import com.example.nbook.ui.components.NBookTopBar
import com.example.nbook.ui.components.TopBarIconButton
import com.example.nbook.ui.theme.LocalNBookTextTiers
import com.example.nbook.ui.theme.NBookDanger
import com.example.nbook.ui.theme.NBookRadius
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing
import com.example.nbook.ui.viewmodel.AutoPhase
import com.example.nbook.ui.viewmodel.AutoViewModel

/**
 * 「自动」页（契约 §22）：录音 → 实时字幕 → AI 草稿 → 手动导入清单。
 * 未开启自动页或未配置 Key 时显示引导并禁用录音。
 */
@Composable
fun AutoScreen(
    onOpenSettings: () -> Unit,
    viewModel: AutoViewModel = viewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 首次录音一次性确认（音频上传 DeepSeek、按时长计费），确认后再请求运行时权限
    var consentGiven by rememberSaveable { mutableStateOf(false) }
    var showConsent by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            permissionDenied = false
            viewModel.startRecording()
        } else {
            permissionDenied = true
        }
    }

    fun requestRecordPermission() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startRecording()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun onRecordClick() {
        when (state.phase) {
            AutoPhase.IDLE -> {
                if (!consentGiven) {
                    showConsent = true
                } else {
                    requestRecordPermission()
                }
            }
            AutoPhase.RECORDING -> viewModel.stopRecording()
            AutoPhase.FINISHING -> Unit
        }
    }

    // 回到页面刷新 Key 配置态；离开页面停止录音并丢弃草稿（契约 §22.4）
    LaunchedEffect(Unit) { viewModel.refreshKeyState() }
    DisposableEffect(Unit) {
        onDispose { viewModel.onLeavePage() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            NBookTopBar(
                titleContent = {
                    Text(
                        text = stringResource(R.string.auto_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = LocalNBookTextTiers.current.title,
                    )
                },
                actions = {
                    TopBarIconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = NBookIcons.Settings,
                            contentDescription = stringResource(R.string.nav_tab_settings),
                            tint = LocalNBookTextTiers.current.secondary,
                            modifier = Modifier.size(NBookSize.icon),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = NBookSpacing.lg)
                .padding(bottom = NBookSize.tabBottomInset + NBookSize.navBottomOffset),
        ) {
            when {
                !state.autoEnabled -> AutoGuide(
                    title = stringResource(R.string.auto_page_switch),
                    message = stringResource(R.string.auto_disabled_hint),
                    actionText = stringResource(R.string.auto_go_settings),
                    onAction = onOpenSettings,
                )

                !state.hasKey -> AutoGuide(
                    title = stringResource(R.string.auto_no_key),
                    message = stringResource(R.string.auto_no_key_hint),
                    actionText = stringResource(R.string.auto_go_settings),
                    onAction = onOpenSettings,
                )

                else -> {
                    TranscriptPanel(
                        transcript = state.transcript,
                        placeholder = stringResource(R.string.auto_transcript_empty),
                        modifier = Modifier.weight(0.42f),
                    )
                    Spacer(modifier = Modifier.height(NBookSpacing.md))
                    DraftsPanel(
                        drafts = state.drafts,
                        onDelete = viewModel::deleteDraft,
                        onImport = viewModel::importDrafts,
                        modifier = Modifier.weight(0.58f),
                    )
                    // 提示 / 错误
                    val errorText = state.error ?: state.notice
                    if (!errorText.isNullOrBlank()) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = if (state.error != null) NBookDanger else LocalNBookTextTiers.current.secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = NBookSpacing.sm)
                                .clickable {
                                    viewModel.clearError()
                                    viewModel.clearNotice()
                                },
                            textAlign = TextAlign.Center,
                        )
                    }
                    RecordControls(
                        phase = state.phase,
                        onToggle = ::onRecordClick,
                    )
                }
            }
        }
    }

    // 首次录音前的一次性确认
    if (showConsent) {
        NBookAlertDialog(
            title = stringResource(R.string.auto_perm_title),
            message = stringResource(R.string.auto_perm_message),
            onDismissRequest = { showConsent = false },
            confirmText = stringResource(R.string.save),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                consentGiven = true
                showConsent = false
                requestRecordPermission()
            },
        )
    }

    // 权限被拒提示（可点掉）
    if (permissionDenied) {
        NBookAlertDialog(
            title = stringResource(R.string.auto_perm_title),
            message = stringResource(R.string.auto_perm_denied),
            onDismissRequest = { permissionDenied = false },
            confirmText = stringResource(R.string.auto_go_settings),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                permissionDenied = false
                onOpenSettings()
            },
        )
    }
}

/** 引导态：未开启自动页 / 未配置 Key。 */
@Composable
private fun AutoGuide(
    title: String,
    message: String,
    actionText: String,
    onAction: () -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = textTiers.title,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(NBookSpacing.sm))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = textTiers.secondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(NBookSpacing.lg))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(NBookRadius.md))
                .background(MaterialTheme.colorScheme.primary)
                .clickable(onClick = onAction)
                .padding(horizontal = NBookSpacing.xl, vertical = NBookSpacing.sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = actionText,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = Color.White,
            )
        }
    }
}

/** 实时字幕面板：内容增长时自动滚到底。 */
@Composable
private fun TranscriptPanel(
    transcript: String,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val textTiers = LocalNBookTextTiers.current
    val scrollState = rememberScrollState()
    // 字幕增长后自动滚到底
    LaunchedEffect(transcript.length) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NBookRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, textTiers.divider.copy(alpha = 0.45f), RoundedCornerShape(NBookRadius.md))
            .padding(NBookSpacing.md),
    ) {
        Text(
            text = stringResource(R.string.auto_transcript),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = textTiers.secondary,
        )
        Spacer(modifier = Modifier.height(NBookSpacing.sm))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState),
        ) {
            Text(
                text = transcript.ifBlank { placeholder },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = if (transcript.isBlank()) textTiers.hint else textTiers.body,
            )
        }
    }
}

/** 草稿列表：可删单条 + 「导入清单」。 */
@Composable
private fun DraftsPanel(
    drafts: List<DraftTask>,
    onDelete: (Int) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textTiers = LocalNBookTextTiers.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NBookRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, textTiers.divider.copy(alpha = 0.45f), RoundedCornerShape(NBookRadius.md))
            .padding(NBookSpacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.auto_drafts),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = textTiers.secondary,
                modifier = Modifier.weight(1f),
            )
            val canImport = drafts.isNotEmpty()
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(NBookRadius.checkbox))
                    .background(
                        if (canImport) MaterialTheme.colorScheme.primary else textTiers.disabled,
                    )
                    .clickable(enabled = canImport, onClick = onImport)
                    .padding(horizontal = NBookSpacing.md, vertical = NBookSpacing.xs),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.auto_import),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = Color.White,
                )
            }
        }
        Spacer(modifier = Modifier.height(NBookSpacing.sm))
        if (drafts.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.auto_drafts_empty),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = textTiers.hint,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = drafts,
                    key = { index, draft -> index.toString() + "-" + draft.title },
                ) { index, draft ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = NBookSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = draft.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = textTiers.body,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = buildList {
                                draft.groupName?.takeIf { it.isNotBlank() }?.let { add(it) }
                                if (draft.priority > 0) add("P" + draft.priority)
                            }.joinToString(" · ")
                            if (meta.isNotEmpty()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = textTiers.secondary,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(NBookSize.checkCircle)
                                .clip(CircleShape)
                                .clickable { onDelete(index) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = NBookIcons.Trash2,
                                contentDescription = stringResource(R.string.auto_delete_draft),
                                tint = textTiers.hint,
                                modifier = Modifier.size(NBookSize.iconSmall),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 录音控制：大圆按钮 + 状态文案。 */
@Composable
private fun RecordControls(
    phase: AutoPhase,
    onToggle: () -> Unit,
) {
    val recording = phase == AutoPhase.RECORDING
    val busy = phase == AutoPhase.FINISHING
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NBookSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(NBookSize.navBadge)
                .clip(CircleShape)
                .background(
                    when {
                        recording -> NBookDanger
                        busy -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    },
                )
                .clickable(enabled = !busy, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (recording) NBookIcons.X else NBookIcons.Mic,
                contentDescription = stringResource(
                    if (recording) R.string.auto_record_stop else R.string.auto_record_start,
                ),
                tint = Color.White,
                modifier = Modifier.size(NBookSize.icon),
            )
        }
        Spacer(modifier = Modifier.height(NBookSpacing.xs))
        Text(
            text = stringResource(
                when (phase) {
                    AutoPhase.RECORDING -> R.string.auto_recording
                    AutoPhase.FINISHING -> R.string.auto_finishing
                    AutoPhase.IDLE -> R.string.auto_idle_hint
                },
            ),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = LocalNBookTextTiers.current.secondary,
        )
    }
}
