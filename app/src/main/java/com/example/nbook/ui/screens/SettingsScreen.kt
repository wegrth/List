package com.example.nbook.ui.screens

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nbook.NBookApplication
import com.example.nbook.R
import com.example.nbook.data.model.CarryOverPolicy
import com.example.nbook.data.model.GroupColors
import com.example.nbook.data.model.DarkModeOption
import com.example.nbook.data.repository.ModuleKeys
import com.example.nbook.data.security.SecureKeyStore
import com.example.nbook.data.util.Dates
import com.example.nbook.reminder.ReminderPermissions
import com.example.nbook.reminder.ReminderScheduler
import com.example.nbook.ui.components.NBookAlertDialog
import com.example.nbook.ui.components.NBookIcons
import com.example.nbook.ui.components.NBookSheet
import com.example.nbook.ui.components.NBookSheetRow
import com.example.nbook.ui.theme.LocalNBookDarkTheme
import com.example.nbook.ui.theme.LocalNBookTextTiers
import com.example.nbook.ui.theme.NBookAvatarDark
import com.example.nbook.ui.theme.NBookAvatarLight
import com.example.nbook.ui.theme.NBookCardDark
import com.example.nbook.ui.theme.NBookCardDividerDark
import com.example.nbook.ui.theme.NBookDanger
import com.example.nbook.ui.theme.NBookCardDividerLight
import com.example.nbook.ui.theme.NBookCardLight
import com.example.nbook.ui.theme.NBookRadius
import com.example.nbook.ui.theme.NBookSearchDark
import com.example.nbook.ui.theme.NBookSearchLight
import com.example.nbook.ui.theme.NBookSize
import com.example.nbook.ui.theme.NBookSpacing
import com.example.nbook.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

/** 自定义颜色 HEX 合法性：严格 #RRGGBB。 */
private val GroupHexPattern = Regex("^#[0-9A-Fa-f]{6}$")

/** 设置页行高 / 卡片圆角 / 搜索框高度 / 头像尺寸（契约 §16.2）。 */
private val SettingsRowHeight = 56.dp
private val SettingsCardRadius = 12.dp
private val SettingsSearchHeight = 44.dp
private val SettingsAvatarSize = 28.dp

/**
 * 设置页（契约 §16.2，参考微信 / QQ 设置页）：
 * 顶栏返回 +「设置」；搜索框；「账号与安全」单卡；「功能 / 隐私 / 关于」分组卡片；
 * 分组标题在卡片外（12sp 次色、上方 24dp）；卡片内行间 1dp 分隔线、行左右 16dp、卡片圆角 12dp。
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as NBookApplication).container
    }
    val scope = rememberCoroutineScope()
    val dark = LocalNBookDarkTheme.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val modules by container.moduleRepository
        .observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyMap())

    // 分组管理（契约 §21.2）：默认折叠，点击行展开分组列表
    val groups by remember { container.groupRepository.observeSummaries(Dates.key()) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var groupsExpanded by rememberSaveable { mutableStateOf(false) }
    // 颜色编辑弹窗：当前分组 + 当前选中色 + 自定义 HSV/HEX 状态
    var colorEditGroupId by remember { mutableStateOf<Long?>(null) }
    var colorEditName by remember { mutableStateOf("") }
    var colorEditSelection by remember { mutableStateOf("") }
    var customExpanded by remember { mutableStateOf(false) }
    var editHue by remember { mutableFloatStateOf(0f) }
    var editSat by remember { mutableFloatStateOf(0f) }
    var editValue by remember { mutableFloatStateOf(0f) }
    var colorEditHex by remember { mutableStateOf("") }

    // 自动页面 / DeepSeek 接口（契约 §22.4）
    var savedApiKey by remember { mutableStateOf(SecureKeyStore.load(context)) }
    var showDeepSeekDialog by remember { mutableStateOf(false) }
    var deepseekBaseUrl by remember { mutableStateOf("") }
    var deepseekModel by remember { mutableStateOf("") }
    var deepseekKey by remember { mutableStateOf("") }
    var deepseekKeyVisible by remember { mutableStateOf(false) }

    var showDarkModeSheet by remember { mutableStateOf(false) }
    var showCarryOverSheet by remember { mutableStateOf(false) }
    var showPermissionSheet by remember { mutableStateOf(false) }
    // 「自动删除」是破坏性策略：先二次确认再保存
    var showAutoDeleteConfirm by remember { mutableStateOf(false) }

    // 权限状态在页面回到前台时刷新（用户可能刚在系统设置里改完）
    var permissionTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permissionTick++ }
    val permissions = remember(permissionTick) {
        PermissionStates(
            notification = ReminderPermissions.hasNotificationPermission(context),
            exactAlarm = ReminderPermissions.canScheduleExactAlarms(context),
            fullScreen = canUseFullScreenIntent(context),
        )
    }
    val versionName = remember(context) { appVersionName(context) }

    fun toast(resId: Int) {
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    fun toggleModule(key: String, enabled: Boolean) {
        scope.launch {
            container.moduleRepository.setEnabled(key, enabled)
            // 模块开关变化后重排提醒（契约 §10.4 / §11.3）
            runCatching { ReminderScheduler.scheduleAll(context) }
        }
    }

    /** HSV → #RRGGBB（大写）。 */
    fun hsvToHex(h: Float, s: Float, v: Float): String = String.format(
        "#%06X",
        0xFFFFFF and android.graphics.Color.HSVToColor(
            floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)),
        ),
    )

    /** HEX → 同步 HSV 滑块 / 输入框（非法 HEX 只更新输入框，不改选中色）。 */
    fun syncCustomFromHex(hex: String) {
        colorEditHex = hex
        val rgb = runCatching { android.graphics.Color.parseColor(hex) }.getOrNull() ?: return
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(rgb, hsv)
        editHue = hsv[0]
        editSat = hsv[1]
        editValue = hsv[2]
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { SettingsTopBar(onBack = onBack) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = NBookSpacing.lg)
                .padding(top = NBookSpacing.sm)
                // 底部留白 > 96dp（tabBottomInset 112 + navBottomOffset 6 + 16），保证分组管理折叠行完整可见
                .padding(bottom = NBookSize.tabBottomInset + NBookSize.navBottomOffset + NBookSpacing.lg),
        ) {
            // 1. 搜索框（本轮仅视觉）
            SearchBox(onClick = { toast(R.string.not_supported_search) })

            // 2. 账号与安全（单条目卡片）
            Spacer(modifier = Modifier.height(NBookSpacing.md))
            SettingsCard {
                AccountSecurityRow(
                    title = stringResource(R.string.account_security),
                    onClick = { toast(R.string.not_open_yet) },
                    avatarColor = if (dark) NBookAvatarDark else NBookAvatarLight,
                )
            }

            // 3. 功能
            SectionLabel(text = stringResource(R.string.function_section))
            SettingsCard {
                ValueRow(
                    title = stringResource(R.string.message_notification),
                    value = permissionStateLabel(permissions.notification),
                    onClick = {
                        context.startActivity(
                            ReminderPermissions.notificationSettingsIntent(context),
                        )
                    },
                )
                CardDivider()
                ValueRow(
                    title = stringResource(R.string.mode_select),
                    value = modeValueLabel(uiState.darkMode),
                    onClick = { showDarkModeSheet = true },
                )
                CardDivider()
                ValueRow(
                    title = stringResource(R.string.decoration_privilege),
                    value = "",
                    onClick = { toast(R.string.not_open_yet) },
                )
                CardDivider()
                // 通用：跨天策略（深色模式由上方「模式选择」承载，避免同一设置出现两次）
                ValueRow(
                    title = stringResource(R.string.general),
                    value = carryOverPolicyLabel(uiState.carryOverPolicy),
                    onClick = { showCarryOverSheet = true },
                )
                CardDivider()
                ValueRow(
                    title = stringResource(R.string.permission_manage),
                    value = "",
                    onClick = { showPermissionSheet = true },
                )
                CardDivider()
                SwitchRow(
                    title = stringResource(R.string.module_must_do),
                    checked = modules[ModuleKeys.MUST_DO] == true,
                    onCheckedChange = { enabled -> toggleModule(ModuleKeys.MUST_DO, enabled) },
                )
                CardDivider()
                // 自动页面（契约 §22.4）：默认关；开启后才出现 DeepSeek 接口配置行
                SwitchRow(
                    title = stringResource(R.string.auto_page_switch),
                    checked = uiState.autoEnabled,
                    onCheckedChange = viewModel::setAutoEnabled,
                )
                if (uiState.autoEnabled) {
                    CardDivider()
                    ValueRow(
                        title = stringResource(R.string.deepseek_api),
                        value = savedApiKey?.takeLast(4)?.let {
                            stringResource(R.string.deepseek_key_saved, it)
                        } ?: stringResource(R.string.deepseek_key_missing),
                        onClick = {
                            deepseekBaseUrl = uiState.aiBaseUrl
                            deepseekModel = uiState.aiModel
                            deepseekKey = ""
                            deepseekKeyVisible = false
                            savedApiKey = SecureKeyStore.load(context)
                            showDeepSeekDialog = true
                        },
                    )
                }
            }
            // 通知未授权时明确提示「提醒不可用」，不静默（契约 §24.4）
            if (!permissions.notification) {
                Text(
                    text = stringResource(R.string.perm_notification_unavailable),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = NBookDanger,
                    modifier = Modifier.padding(
                        start = NBookSpacing.lg,
                        end = NBookSpacing.lg,
                        top = NBookSpacing.sm,
                    ),
                )
            }

            // 跨天策略作用范围说明（不追溯历史数据）
            Text(
                text = stringResource(R.string.carry_over_scope_hint),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = LocalNBookTextTiers.current.secondary,
                modifier = Modifier.padding(
                    start = NBookSpacing.lg,
                    end = NBookSpacing.lg,
                    top = NBookSpacing.sm,
                ),
            )

            // 4. 分组管理（契约 §21.2）：默认折叠一行，展开后显示各分组颜色行
            if (groups.isNotEmpty()) {
                // 折叠行自带「分组管理」标题，这里只补区域间距
                Spacer(modifier = Modifier.height(NBookSpacing.xl))
                SettingsCard {
                    GroupManageHeaderRow(
                        title = stringResource(R.string.group_manage),
                        count = groups.size,
                        expanded = groupsExpanded,
                        onClick = { groupsExpanded = !groupsExpanded },
                    )
                    if (groupsExpanded) {
                        groups.forEachIndexed { index, group ->
                            CardDivider()
                            val hex = GroupColors.resolve(group.color, index)
                            GroupColorRow(
                                name = group.name,
                                color = parseGroupColorHex(hex),
                                onClick = {
                                    colorEditGroupId = group.groupId
                                    colorEditName = group.name
                                    colorEditSelection = hex
                                    colorEditHex = hex
                                    customExpanded = false
                                    syncCustomFromHex(hex)
                                },
                            )
                        }
                    }
                }
            }

            // 5. 隐私（占位）
            SectionLabel(text = stringResource(R.string.privacy_section))
            SettingsCard {
                val placeholders = listOf(
                    R.string.privacy_settings,
                    R.string.personal_info_list,
                    R.string.third_party_list,
                    R.string.personal_info_protection,
                )
                placeholders.forEachIndexed { index, resId ->
                    if (index > 0) CardDivider()
                    ValueRow(
                        title = stringResource(resId),
                        value = "",
                        onClick = { toast(R.string.not_open_yet) },
                    )
                }
            }

            // 6. 关于
            SectionLabel(text = stringResource(R.string.about_section))
            SettingsCard {
                ValueRow(
                    title = stringResource(R.string.about_app),
                    value = stringResource(R.string.about_app_value, versionName),
                    onClick = null,
                )
            }
        }
    }

    // 分组颜色选择弹窗（契约 §21.2）：8 色调色板，选中打勾，保存立即写库
    colorEditGroupId?.let { groupId ->
        NBookAlertDialog(
            title = stringResource(R.string.group_color),
            message = colorEditName,
            onDismissRequest = { colorEditGroupId = null },
            confirmText = stringResource(R.string.save),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                val hex = colorEditSelection
                colorEditGroupId = null
                scope.launch {
                    runCatching { container.groupRepository.updateColor(groupId, hex) }
                }
            },
            body = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(NBookSpacing.md),
                ) {
                    // 上半：8 色快捷网格（点一下即选中）
                    GroupColors.PALETTE.chunked(4).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(NBookSpacing.md),
                        ) {
                            row.forEach { hex ->
                                val selected = colorEditSelection.equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(parseGroupColorHex(hex)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                colorEditSelection = hex
                                                syncCustomFromHex(hex)
                                            },
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = NBookIcons.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(NBookSize.iconSmall),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // 下半：自定义（HSV 三滑块 + 实时预览 + HEX 输入，合法才保存）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { customExpanded = !customExpanded }
                            .padding(vertical = NBookSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.custom_color),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = LocalNBookTextTiers.current.body,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = NBookIcons.ChevronDown,
                            contentDescription = null,
                            tint = LocalNBookTextTiers.current.hint,
                            modifier = Modifier
                                .size(NBookSize.iconSmall)
                                .rotate(if (customExpanded) 180f else 0f),
                        )
                    }
                    if (customExpanded) {
                        val preview = parseGroupColorHex(colorEditSelection)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(preview)
                                    .border(1.dp, LocalNBookTextTiers.current.divider, RoundedCornerShape(8.dp)),
                            )
                            Spacer(modifier = Modifier.width(NBookSpacing.md))
                            Text(
                                text = colorEditHex.ifBlank { stringResource(R.string.color_hex) },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = LocalNBookTextTiers.current.body,
                            )
                        }
                        ColorSliderRow(
                            label = "H",
                            value = editHue,
                            range = 0f..360f,
                            onChange = {
                                editHue = it
                                colorEditSelection = hsvToHex(editHue, editSat, editValue)
                                colorEditHex = colorEditSelection
                            },
                        )
                        ColorSliderRow(
                            label = "S",
                            value = editSat,
                            range = 0f..1f,
                            onChange = {
                                editSat = it
                                colorEditSelection = hsvToHex(editHue, editSat, editValue)
                                colorEditHex = colorEditSelection
                            },
                        )
                        ColorSliderRow(
                            label = "V",
                            value = editValue,
                            range = 0f..1f,
                            onChange = {
                                editValue = it
                                colorEditSelection = hsvToHex(editHue, editSat, editValue)
                                colorEditHex = colorEditSelection
                            },
                        )
                        // HEX 输入框：合法（#RRGGBB）才更新选中色，非法不保存
                        BasicTextField(
                            value = colorEditHex,
                            onValueChange = { raw ->
                                val text = raw.take(7)
                                colorEditHex = text
                                if (GroupHexPattern.matches(text)) {
                                    colorEditSelection = text.uppercase()
                                    syncCustomFromHex(colorEditSelection)
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                color = LocalNBookTextTiers.current.body,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (dark) NBookCardDark else NBookCardLight)
                                .border(
                                    1.dp,
                                    LocalNBookTextTiers.current.divider,
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = NBookSpacing.md, vertical = NBookSpacing.sm),
                        )
                    }
                }
            },
        )
    }

    // DeepSeek 接口配置弹窗（契约 §22.4）：baseURL / 模型 / API Key（Key 加密存储，可显隐/清除）
    if (showDeepSeekDialog) {
        NBookAlertDialog(
            title = stringResource(R.string.deepseek_api),
            onDismissRequest = { showDeepSeekDialog = false },
            confirmText = stringResource(R.string.save),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                viewModel.setAiBaseUrl(deepseekBaseUrl)
                viewModel.setAiModel(deepseekModel)
                if (deepseekKey.isNotBlank()) {
                    SecureKeyStore.save(context, deepseekKey.trim())
                    savedApiKey = SecureKeyStore.load(context)
                }
                showDeepSeekDialog = false
            },
            body = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(NBookSpacing.md),
                ) {
                    SettingTextField(
                        label = stringResource(R.string.deepseek_base_url),
                        value = deepseekBaseUrl,
                        onChange = { deepseekBaseUrl = it.trim() },
                    )
                    SettingTextField(
                        label = stringResource(R.string.deepseek_model),
                        value = deepseekModel,
                        onChange = { deepseekModel = it.trim() },
                    )
                    SettingTextField(
                        label = stringResource(R.string.deepseek_api_key),
                        value = deepseekKey,
                        onChange = { deepseekKey = it.trim() },
                        password = !deepseekKeyVisible,
                        placeholder = savedApiKey?.takeLast(4)?.let {
                            stringResource(R.string.deepseek_key_saved, it)
                        } ?: stringResource(R.string.deepseek_key_missing),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                if (deepseekKeyVisible) R.string.hide else R.string.show,
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { deepseekKeyVisible = !deepseekKeyVisible }
                                .padding(horizontal = NBookSpacing.sm, vertical = NBookSpacing.xs),
                        )
                        Spacer(modifier = Modifier.width(NBookSpacing.md))
                        Text(
                            text = stringResource(R.string.clear),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = NBookDanger,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    deepseekKey = ""
                                    SecureKeyStore.clear(context)
                                    savedApiKey = null
                                }
                                .padding(horizontal = NBookSpacing.sm, vertical = NBookSpacing.xs),
                        )
                    }
                }
            },
        )
    }

    // 深色模式 / 模式选择选择（统一弹层风格，契约 §12.1）
    if (showDarkModeSheet) {
        NBookSheet(
            onDismissRequest = { showDarkModeSheet = false },
            title = stringResource(R.string.mode_select),
        ) {
            DarkModeOption.entries.forEach { mode ->
                NBookSheetRow(
                    label = modeValueLabel(mode),
                    selected = uiState.darkMode == mode,
                    onClick = {
                        viewModel.setDarkMode(mode)
                        showDarkModeSheet = false
                    },
                )
            }
        }
    }

    // 跨天策略选择（统一弹层风格，契约 §12.1）
    if (showCarryOverSheet) {
        NBookSheet(
            onDismissRequest = { showCarryOverSheet = false },
            title = stringResource(R.string.carry_over_row),
        ) {
            CarryOverPolicy.entries.forEach { policy ->
                NBookSheetRow(
                    label = carryOverPolicyLabel(policy),
                    selected = uiState.carryOverPolicy == policy,
                    onClick = {
                        showCarryOverSheet = false
                        if (policy == CarryOverPolicy.AUTO_DELETE) {
                            // 破坏性操作：弹二次确认，确认后才保存
                            showAutoDeleteConfirm = true
                        } else {
                            viewModel.setCarryOverPolicy(policy)
                        }
                    },
                )
            }
        }
    }

    // 跨天策略「自动删除」二次确认
    if (showAutoDeleteConfirm) {
        NBookAlertDialog(
            title = stringResource(R.string.carry_over_auto_delete_confirm_title),
            message = stringResource(R.string.carry_over_auto_delete_confirm_message),
            onDismissRequest = { showAutoDeleteConfirm = false },
            confirmText = stringResource(R.string.save),
            onConfirm = {
                viewModel.setCarryOverPolicy(CarryOverPolicy.AUTO_DELETE)
                showAutoDeleteConfirm = false
            },
            dismissText = stringResource(R.string.cancel),
            danger = true,
        )
    }

    // 权限管理子页（3 项状态 + 跳系统设置；通知已在功能卡「消息通知」行，避免重复）
    if (showPermissionSheet) {
        NBookSheet(
            onDismissRequest = { showPermissionSheet = false },
            title = stringResource(R.string.permission_manage),
        ) {
            // 1) 通知权限（API 33+ 运行期授权 / 系统通知开关，跳应用通知设置页）
            NBookSheetRow(
                label = stringResource(R.string.perm_notification) + "  " +
                    permissionStateLabel(permissions.notification),
                selected = false,
                onClick = {
                    showPermissionSheet = false
                    runCatching {
                        context.startActivity(
                            ReminderPermissions.notificationSettingsIntent(context),
                        )
                    }
                },
            )
            // 2) 精确闹钟（API 31+ 默认不授予，契约 §24.1）
            NBookSheetRow(
                label = stringResource(R.string.perm_exact_alarm) + "  " +
                    permissionStateLabel(permissions.exactAlarm),
                selected = false,
                onClick = {
                    showPermissionSheet = false
                    val intent = ReminderPermissions.exactAlarmSettingsIntent(context)
                    if (intent != null) {
                        runCatching { context.startActivity(intent) }
                    } else {
                        // API 30 及以下没有精确闹钟授权概念
                        toast(R.string.perm_not_supported)
                    }
                },
            )
            // 3) 全屏通知（仅 API 34+ 需要用户允许，跳专属系统设置页）
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                NBookSheetRow(
                    label = stringResource(R.string.perm_full_screen) + "  " +
                        permissionStateLabel(permissions.fullScreen),
                    selected = false,
                    onClick = {
                        showPermissionSheet = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            runCatching {
                                context.startActivity(fullScreenIntentSettingsIntent(context))
                            }
                        }
                    },
                )
            }
            // 未授权时弹层内也给出明确的「提醒不可用」提示
            if (!permissions.notification) {
                Text(
                    text = stringResource(R.string.perm_notification_unavailable),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = NBookDanger,
                    modifier = Modifier.padding(top = NBookSpacing.sm),
                )
            }
        }
    }
}

/** 权限管理三段状态（契约 §24.4）：通知权限 / 精确闹钟 / 全屏通知（API 34+ 才有限制）。 */
private data class PermissionStates(
    val notification: Boolean,
    val exactAlarm: Boolean,
    val fullScreen: Boolean,
)

/** 全屏通知权限（API 34+）：NotificationManager.canUseFullScreenIntent()；更低版本系统不限制。 */
private fun canUseFullScreenIntent(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
    return runCatching {
        context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: false
    }.getOrDefault(false)
}

/** 跳系统「全屏通知」授权页（API 34+，契约 §24.1）。 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun fullScreenIntentSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
        .setData(Uri.parse("package:" + context.packageName))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

@SuppressLint("PackageManagerGetSignatures")
private fun appVersionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull().orEmpty().ifEmpty { "1.0" }

/** 48dp 顶栏：左返回 24dp、标题居中 20sp（契约 §11.1）。 */
@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    val textTiers = LocalNBookTextTiers.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(NBookSize.topBar)
            .padding(horizontal = NBookSpacing.sm),
    ) {
        Box(
            modifier = Modifier
                .size(NBookSize.touchLarge)
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(NBookRadius.md))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = NBookIcons.ArrowLeft,
                contentDescription = stringResource(R.string.back),
                tint = textTiers.title,
                modifier = Modifier.size(NBookSize.icon),
            )
        }
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.titleLarge,
            color = textTiers.title,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/** 搜索框：圆角 12、底色 #1C1C1C（浅色 #F3F3F3）、内高 44dp、左放大镜 20dp + 占位「搜索」。 */
@Composable
private fun SearchBox(onClick: () -> Unit) {
    val dark = LocalNBookDarkTheme.current
    val textTiers = LocalNBookTextTiers.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsSearchHeight)
            .clip(RoundedCornerShape(SettingsCardRadius))
            .background(if (dark) NBookSearchDark else NBookSearchLight)
            .clickable(onClick = onClick)
            .padding(horizontal = NBookSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = NBookIcons.Search,
            contentDescription = null,
            tint = textTiers.secondary,
            modifier = Modifier.size(NBookSize.iconSmall),
        )
        Spacer(modifier = Modifier.width(NBookSpacing.sm))
        Text(
            text = stringResource(R.string.search),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = textTiers.secondary,
            maxLines = 1,
        )
    }
}

/** 卡片容器：圆角 12dp、底 #1C1C1C（浅 #FFFFFF）。 */
@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalNBookDarkTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SettingsCardRadius))
            .background(if (dark) NBookCardDark else NBookCardLight),
        content = content,
    )
}

/** 卡片内行间分隔线：1dp，深 #2A2A2A / 浅 #EEEEEE，左缩进 16dp。 */
@Composable
private fun CardDivider() {
    val dark = LocalNBookDarkTheme.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = NBookSpacing.lg)
            .height(1.dp)
            .background(if (dark) NBookCardDividerDark else NBookCardDividerLight),
    )
}

/** 设置弹窗输入框：12sp 标签 + 圆角输入框（密码框可选、空白时显示占位）。 */
@Composable
private fun SettingTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    password: Boolean = false,
    placeholder: String = "",
) {
    val textTiers = LocalNBookTextTiers.current
    val dark = LocalNBookDarkTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(NBookSpacing.xs)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = textTiers.secondary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (dark) NBookCardDark else NBookCardLight)
                .border(1.dp, textTiers.divider, RoundedCornerShape(8.dp))
                .padding(horizontal = NBookSpacing.md, vertical = NBookSpacing.sm),
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = textTiers.hint,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    color = textTiers.body,
                ),
                visualTransformation = if (password) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
                    imeAction = ImeAction.Done,
                ),
            )
        }
    }
}

/** 分组管理折叠行：左标题 + 右「n 个」+ chevron（展开时旋转 180°）。 */
@Composable
private fun GroupManageHeaderRow(
    title: String,
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsRowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = NBookSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = textTiers.body,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.group_count, count),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = textTiers.secondary,
        )
        Spacer(modifier = Modifier.width(NBookSpacing.xs))
        Icon(
            imageVector = NBookIcons.ChevronDown,
            contentDescription = null,
            tint = textTiers.hint,
            modifier = Modifier
                .size(NBookSize.iconSmall)
                .rotate(if (expanded) 180f else 0f),
        )
    }
}

/** 自定义颜色滑块行：左 12sp 标签 + Slider。 */
@Composable
private fun ColorSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = textTiers.secondary,
            modifier = Modifier.width(16.dp),
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 分组行：56dp，左清单名、右 24dp 圆角色块（分组解析色）+ chevron。 */
@Composable
private fun GroupColorRow(
    name: String,
    color: Color,
    onClick: () -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsRowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = NBookSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = textTiers.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(color),
        )
        Spacer(modifier = Modifier.width(NBookSpacing.sm))
        Icon(
            imageVector = NBookIcons.ChevronRight,
            contentDescription = null,
            tint = textTiers.hint,
            modifier = Modifier.size(NBookSize.iconSmall),
        )
    }
}

/** 分组色 hex → Compose Color；解析失败回退调色板首色 #5B8FF5。 */
private fun parseGroupColorHex(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(Color(0xFF5B8FF5))

/** 分组标题：卡片外、12sp 次色、上方 24dp / 下方 8dp。 */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        color = LocalNBookTextTiers.current.secondary,
        modifier = Modifier.padding(top = NBookSpacing.xl, bottom = NBookSpacing.sm),
    )
}

/** 账号与安全行：左标题、右侧圆形头像占位 28dp + chevron。 */
@Composable
private fun AccountSecurityRow(
    title: String,
    onClick: () -> Unit,
    avatarColor: androidx.compose.ui.graphics.Color,
) {
    val textTiers = LocalNBookTextTiers.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsRowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = NBookSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = textTiers.body,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(SettingsAvatarSize)
                .clip(CircleShape)
                .background(avatarColor),
        )
        Spacer(modifier = Modifier.width(NBookSpacing.sm))
        Icon(
            imageVector = NBookIcons.ChevronRight,
            contentDescription = null,
            tint = textTiers.hint,
            modifier = Modifier.size(NBookSize.iconSmall),
        )
    }
}

/** 值行：56dp、左右 16dp、左 16sp 标题、右侧值 + 可选 chevron。 */
@Composable
private fun ValueRow(
    title: String,
    value: String,
    onClick: (() -> Unit)?,
    trailingChevron: Boolean = onClick != null,
) {
    val textTiers = LocalNBookTextTiers.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsRowHeight)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = NBookSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = textTiers.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (value.isNotEmpty()) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = textTiers.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (trailingChevron) Spacer(modifier = Modifier.width(NBookSpacing.xs))
            }
            if (trailingChevron) {
                Icon(
                    imageVector = NBookIcons.ChevronRight,
                    contentDescription = null,
                    tint = textTiers.hint,
                    modifier = Modifier.size(NBookSize.iconSmall),
                )
            }
        }
    }
}

/** 开关行：56dp、左右 16dp、左 16sp 标题、右侧 Switch。 */
@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val textTiers = LocalNBookTextTiers.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsRowHeight)
            .padding(horizontal = NBookSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = textTiers.body,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** 权限行状态：「已授权 / 未授权」（契约 §24.4 未授权不得静默）。 */
@Composable
private fun permissionStateLabel(granted: Boolean): String = stringResource(
    if (granted) R.string.perm_granted else R.string.perm_denied,
)

/** 模式选择当前值：普通模式 / 深色模式 / 跟随系统（契约 §16.2 行尾显示当前值）。 */
@Composable
private fun modeValueLabel(mode: DarkModeOption): String = when (mode) {
    DarkModeOption.FOLLOW_SYSTEM -> stringResource(R.string.follow_system)
    DarkModeOption.LIGHT -> stringResource(R.string.normal_mode)
    DarkModeOption.DARK -> stringResource(R.string.force_dark)
}

@Composable
private fun carryOverPolicyLabel(policy: CarryOverPolicy): String = when (policy) {
    CarryOverPolicy.CARRY_OVER -> stringResource(R.string.carry_over_to_today)
    CarryOverPolicy.KEEP_ORIGINAL -> stringResource(R.string.keep_original_date)
    CarryOverPolicy.AUTO_DELETE -> stringResource(R.string.auto_delete)
}
