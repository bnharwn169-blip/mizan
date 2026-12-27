package com.yazan.core.ui.screens

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai.assistance.operit.R
import com.yazan.core.adb.YazanPermissions
import com.yazan.core.config.YazanApiKeyEntry
import com.yazan.core.config.YazanBackupCrypto
import com.yazan.core.config.YazanConfig
import com.yazan.core.config.YazanProviderType
import com.yazan.core.config.YazanSettings
import com.yazan.core.config.YazanThemeMode
import com.yazan.core.llm.LocalGgufImporter
import com.yazan.core.llm.YazanCloudClient
import com.yazan.core.llm.YazanKeyDetector
import com.yazan.core.media.YazanBookDocument
import com.yazan.core.media.YazanPdfEngine
import com.yazan.core.safety.SafeModeController
import com.yazan.core.safety.YazanDoctor
import com.yazan.core.state.YazanChatMessage
import com.yazan.core.state.YazanPhase
import com.yazan.core.state.YazanStateBus
import com.yazan.core.tools.ClipboardTool
import com.yazan.core.ui.bubble.BorderlessRobotBubble
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class YazanMainTab(val labelAr: String) {
    HOME("يزن"),
    TOOLS("الأدوات"),
    SETTINGS("الإعدادات"),
}

enum class YazanSubRoute {
    NONE,
    MODELS,
    ADB,
    MAINTENANCE,
    READER,
    DUBBING,
    DOCTOR,
}

@Composable
fun YazanShell(
    onSendCommand: (String) -> Unit,
    onSendLocalCommand: (String) -> Unit = onSendCommand,
    onStartVoice: () -> Unit,
    onRequestRuntimePermissions: () -> Unit = {},
    onPickLocalGguf: () -> Unit,
    onTestApiKey: (YazanApiKeyEntry, (String) -> Unit) -> Unit = { _, cb -> cb("غير متاح") },
    onQuickConnectClipboard: ((String, Boolean) -> Unit) -> Unit = { cb -> cb("غير متاح", false) },
    onFetchModelsForKey: (YazanApiKeyEntry, (List<String>, String?) -> Unit) -> Unit = { _, cb -> cb(emptyList(), null) },
    onSpeakText: (String) -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    onStartOverlayBubble: () -> Unit = {},
    onRunSelfBootstrap: () -> Unit = {},
    onRescanMdns: () -> Unit = {},
    onSettingsChanged: (YazanSettings) -> Unit = {},
    onOpenFullOperit: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by YazanStateBus.state.collectAsState()
    val config = remember { YazanConfig(context) }
    var settings by remember { mutableStateOf(config.load()) }
    var currentTab by remember { mutableStateOf(YazanMainTab.HOME) }
    var subRoute by remember { mutableStateOf(YazanSubRoute.NONE) }
    var inputText by remember { mutableStateOf("") }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (subRoute == YazanSubRoute.NONE) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp,
                    ) {
                        YazanMainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Text(
                                        text = when (tab) {
                                            YazanMainTab.HOME -> "○"
                                            YazanMainTab.TOOLS -> "⊞"
                                            YazanMainTab.SETTINGS -> "⚙"
                                        },
                                        fontSize = 18.sp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.labelAr,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Minimal header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (subRoute != YazanSubRoute.NONE) {
                                Text(
                                    text = "›",
                                    fontSize = 24.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clickable { subRoute = YazanSubRoute.NONE }
                                        .padding(end = 6.dp),
                                )
                            }
                            Text(
                                text = when (subRoute) {
                                    YazanSubRoute.NONE -> currentTab.labelAr
                                    YazanSubRoute.MODELS -> "النماذج والمفاتيح"
                                    YazanSubRoute.ADB -> "الأذونات وWireless ADB"
                                    YazanSubRoute.MAINTENANCE -> "الصيانة الخفيفة"
                                    YazanSubRoute.READER -> "قارئ الكتب والـ PDF"
                                    YazanSubRoute.DUBBING -> "الدبلجة العربية"
                                    YazanSubRoute.DOCTOR -> "تشخيص يزن الذاتي"
                                },
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            if (subRoute == YazanSubRoute.NONE && currentTab == YazanMainTab.HOME) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(state.phase.accentHex)),
                                )
                            }
                        }

                        if (subRoute == YazanSubRoute.NONE && currentTab == YazanMainTab.HOME) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (state.messages.isNotEmpty()) {
                                    Text(
                                        text = "مسح",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.clickable { YazanStateBus.clearMessages() },
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.clickable { subRoute = YazanSubRoute.MODELS },
                                ) {
                                    Text(
                                        text = "${state.activeProviderLabel} ▾",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when {
                            subRoute == YazanSubRoute.MODELS -> ModelsSubScreen(
                                settings = settings,
                                onSettingsUpdate = { updated ->
                                    settings = updated
                                    config.save(updated)
                                    onSettingsChanged(updated)
                                },
                                onPickLocalGguf = onPickLocalGguf,
                                onTestApiKey = onTestApiKey,
                                onQuickConnectClipboard = { cb ->
                                    onQuickConnectClipboard { msg, ok ->
                                        if (ok) settings = config.load()
                                        cb(msg, ok)
                                    }
                                },
                                onFetchModelsForKey = onFetchModelsForKey,
                                onTryLocalNow = {
                                    subRoute = YazanSubRoute.NONE
                                    currentTab = YazanMainTab.HOME
                                    onSendLocalCommand("مرحباً يزن، عرّف بنفسك بجملة قصيرة.")
                                },
                                onExportEncrypted = { pass ->
                                    runCatching {
                                        val enc = YazanBackupCrypto.encrypt(config.exportJson(), pass)
                                        ClipboardTool.writeText(context, enc, "YazanBackup")
                                        "تم نسخ النسخة الاحتياطية المشفّرة إلى الحافظة"
                                    }.getOrElse { "فشل التشفير: ${it.message}" }
                                },
                                onImportEncrypted = { pass ->
                                    runCatching {
                                        val raw = ClipboardTool.readText(context) ?: error("الحافظة فارغة")
                                        val plain = YazanBackupCrypto.decrypt(raw, pass)
                                        check(config.importJson(plain)) { "تنسيق غير صالح" }
                                        val reloaded = config.load()
                                        settings = reloaded
                                        onSettingsChanged(reloaded)
                                        "تمت استعادة الإعدادات والمفاتيح بنجاح"
                                    }.getOrElse { "فشل الاستيراد: ${it.message}" }
                                },
                            )
                            subRoute == YazanSubRoute.ADB -> AdbSubScreen(
                                onRequestRuntimePermissions = onRequestRuntimePermissions,
                                onRunSelfBootstrap = onRunSelfBootstrap,
                                onRescanMdns = onRescanMdns,
                                onStartOverlayBubble = onStartOverlayBubble,
                                onOpenFullOperit = onOpenFullOperit,
                            )
                            subRoute == YazanSubRoute.MAINTENANCE -> MaintenanceSubScreen(
                                onRun = { cmd ->
                                    subRoute = YazanSubRoute.NONE
                                    currentTab = YazanMainTab.HOME
                                    onSendCommand(cmd)
                                },
                            )
                            subRoute == YazanSubRoute.READER -> ReaderSubScreen(
                                onSpeak = onSpeakText,
                                onStopSpeak = onStopSpeaking,
                                onSummarizePage = { pageText ->
                                    subRoute = YazanSubRoute.NONE
                                    currentTab = YazanMainTab.HOME
                                    onSendCommand("لخّص النص التالي في 3–5 نقاط واضحة:\n\n${pageText.take(3500)}")
                                },
                            )
                            subRoute == YazanSubRoute.DUBBING -> DubbingSubScreen(
                                initialBuffer = settings.defaultDubBufferSeconds,
                                onBufferChange = { value ->
                                    settings = settings.copy(defaultDubBufferSeconds = value)
                                    config.save(settings)
                                },
                                onTranslateSubtitle = { text ->
                                    subRoute = YazanSubRoute.NONE
                                    currentTab = YazanMainTab.HOME
                                    onSendCommand("ترجم النص التالي إلى عربية طبيعية جاهزة للدبلجة:\n\n$text")
                                },
                            )
                            subRoute == YazanSubRoute.DOCTOR -> DoctorSubScreen(
                                onFixPermissions = { subRoute = YazanSubRoute.ADB },
                            )
                            currentTab == YazanMainTab.HOME -> HomeTabContent(
                                messages = state.messages,
                                isBusy = state.phase == YazanPhase.THINKING || state.phase == YazanPhase.RUNNING,
                                isListening = state.phase == YazanPhase.LISTENING,
                                inputText = inputText,
                                onInputChange = { inputText = it },
                                onSend = {
                                    val text = inputText.trim()
                                    if (text.isNotEmpty()) {
                                        inputText = ""
                                        onSendCommand(text)
                                    }
                                },
                                onStop = { YazanStateBus.triggerEmergencyStop() },
                                onStartVoice = onStartVoice,
                                onQuickConnect = {
                                    onQuickConnectClipboard { msg, ok ->
                                        YazanStateBus.emitToast(msg)
                                        if (ok) settings = config.load()
                                    }
                                },
                                onSpeak = onSpeakText,
                                onCopy = { ClipboardTool.writeText(context, it, "YazanReply") },
                                onOpenModels = { subRoute = YazanSubRoute.MODELS },
                                onOpenAdb = { subRoute = YazanSubRoute.ADB },
                                hasAnyProvider = settings.apiKeys.any { it.enabled && it.apiKey.isNotBlank() } ||
                                    LocalGgufImporter.listInstalledModels().isNotEmpty(),
                            )
                            currentTab == YazanMainTab.TOOLS -> ToolsTabContent(
                                onOpen = { subRoute = it },
                                onOpenWorkspace = onOpenFullOperit,
                                onStartOverlay = onStartOverlayBubble,
                            )
                            currentTab == YazanMainTab.SETTINGS -> SettingsTabContent(
                                settings = settings,
                                safeMode = state.safeModeEnabled,
                                adbConnected = state.adbConnected,
                                onToggleSafeMode = { SafeModeController.toggle(context) },
                                onCycleTheme = {
                                    val next = when (settings.themeMode) {
                                        YazanThemeMode.DARK -> YazanThemeMode.LIGHT
                                        YazanThemeMode.LIGHT -> YazanThemeMode.SYSTEM
                                        YazanThemeMode.SYSTEM -> YazanThemeMode.DARK
                                    }
                                    val updated = settings.copy(themeMode = next)
                                    settings = updated
                                    config.save(updated)
                                    onSettingsChanged(updated)
                                },
                                onToggleDynamicColor = {
                                    val updated = settings.copy(dynamicColor = !settings.dynamicColor)
                                    settings = updated
                                    config.save(updated)
                                    onSettingsChanged(updated)
                                },
                                onOpen = { subRoute = it },
                                onOpenFullOperit = onOpenFullOperit,
                            )
                        }
                    }
                }

                // Floating borderless robot bubble
                BorderlessRobotBubble(
                    state = state,
                    onToggleMenu = { YazanStateBus.setBubbleExpanded(!state.bubbleExpanded) },
                    onTalkNow = {
                        YazanStateBus.setBubbleExpanded(false)
                        onStartVoice()
                    },
                    onToggleSafeMode = {
                        YazanStateBus.setBubbleExpanded(false)
                        SafeModeController.toggle(context)
                    },
                    onEmergencyStop = { YazanStateBus.triggerEmergencyStop() },
                    onHideGoAway = { YazanStateBus.setBubbleVisible(false) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 16.dp,
                            bottom = if (currentTab == YazanMainTab.HOME && subRoute == YazanSubRoute.NONE) 82.dp else 16.dp,
                        ),
                )
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    messages: List<YazanChatMessage>,
    isBusy: Boolean,
    isListening: Boolean,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onStartVoice: () -> Unit,
    onQuickConnect: () -> Unit,
    onSpeak: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenModels: () -> Unit,
    onOpenAdb: () -> Unit,
    hasAnyProvider: Boolean,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        if (messages.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_yazan_robot),
                    contentDescription = "يزن",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(68.dp),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "أهلاً، كيف أساعدك؟",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isListening) "أستمع الآن... تحدّث" else "قل «يزن» أو اكتب أي أمر",
                    fontSize = 13.sp,
                    color = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasAnyProvider) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(onClick = onQuickConnect, shape = CircleShape) {
                        Text("لصق مفتاح API وربط تلقائي ⚡", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenModels, shape = CircleShape) {
                            Text("إعداد يدوي", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onOpenAdb, shape = CircleShape) {
                            Text("الأذونات", fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        onSpeak = onSpeak,
                        onCopy = onCopy,
                    )
                }
            }
        }

        // Calm floating input bar
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (isListening) Color(0xFF34D399) else MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onStartVoice),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (isListening) "●" else "🎤", fontSize = 15.sp, color = Color(0xFF06121A))
                }
                TextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = { Text("اكتب ليزن...", fontSize = 13.sp) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                if (isBusy) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0x33F87171))
                            .clickable(onClick = onStop),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("■", fontSize = 14.sp, color = Color(0xFFF87171))
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onSend),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("↑", fontSize = 18.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: YazanChatMessage,
    onSpeak: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    val align = if (message.isUser) Alignment.CenterStart else Alignment.CenterEnd
    val bgColor = when {
        message.isError -> Color(0x26F87171)
        message.isUser -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.surface
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = align) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = bgColor,
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (message.meta.isNotBlank()) {
                    Text(
                        text = message.meta,
                        fontSize = 11.sp,
                        color = if (message.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }

                // Automatic BiDi rendering: split ```code``` blocks as LTR monospace
                val segments = remember(message.text) { splitMarkdownCode(message.text) }
                if (segments.isEmpty() && message.isStreaming) {
                    Text("...", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    segments.forEach { (isCode, content) ->
                        if (isCode) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF0A0D12),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = content,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFF6EE7B7),
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        } else if (content.isNotBlank()) {
                            Text(
                                text = content,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                color = if (message.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                if (!message.isUser && !message.isStreaming && message.text.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 2.dp)) {
                        Text(
                            "نسخ",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { onCopy(message.text) },
                        )
                        Text(
                            "قراءة صوتية",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onSpeak(message.text) },
                        )
                    }
                }
            }
        }
    }
}

private fun splitMarkdownCode(text: String): List<Pair<Boolean, String>> {
    if (!text.contains("```")) return if (text.isEmpty()) emptyList() else listOf(false to text)
    val result = mutableListOf<Pair<Boolean, String>>()
    val parts = text.split("```")
    parts.forEachIndexed { idx, part ->
        val isCode = idx % 2 == 1
        val clean = if (isCode) part.substringAfter('\n', part).trimEnd() else part.trim()
        if (clean.isNotEmpty()) result.add(isCode to clean)
    }
    return result
}

@Composable
private fun ToolsTabContent(
    onOpen: (YazanSubRoute) -> Unit,
    onOpenWorkspace: () -> Unit,
    onStartOverlay: () -> Unit,
) {
    val state by YazanStateBus.state.collectAsState()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolTile("📚", "قراءة الكتب", "PDF / TXT فعلي", Modifier.weight(1f)) { onOpen(YazanSubRoute.READER) }
                ToolTile("🎧", "الدبلجة", "فيديو وترجمة", Modifier.weight(1f)) { onOpen(YazanSubRoute.DUBBING) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolTile("💻", "مساحة Operit الكاملة", "Ubuntu • MCP • Shizuku", Modifier.weight(1f), onOpenWorkspace)
                ToolTile("🩺", "صيانة خفيفة", "كاش، انهيارات، بطارية", Modifier.weight(1f)) { onOpen(YazanSubRoute.MAINTENANCE) }
            }
        }
        item {
            ToolTile("🤖", "تشغيل الفقاعة فوق كل التطبيقات", "FloatingChatService الحقيقي", Modifier.fillMaxWidth(), onStartOverlay)
        }
        if (state.backgroundTasks.isNotEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("مهام الخلفية الحالية", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        state.backgroundTasks.forEach { task ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(task.title, fontSize = 13.sp)
                                    Text("${task.progressPercent}%", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                }
                                LinearProgressIndicator(
                                    progress = { task.progressPercent / 100f },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                )
                                if (task.detail.isNotBlank()) {
                                    Text(task.detail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTile(icon: String, title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(icon, fontSize = 22.sp)
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsTabContent(
    settings: YazanSettings,
    safeMode: Boolean,
    adbConnected: Boolean,
    onToggleSafeMode: () -> Unit,
    onCycleTheme: () -> Unit,
    onToggleDynamicColor: () -> Unit,
    onOpen: (YazanSubRoute) -> Unit,
    onOpenFullOperit: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column {
                    SettingsRow("النماذج والمفاتيح", "${settings.apiKeys.count { it.enabled }} مفاتيح • GGUF محلي حر", "‹") { onOpen(YazanSubRoute.MODELS) }
                    SettingsRow("البروكسي المدمج", "HTTP / SOCKS5 (توجيه ذكي)", if (settings.proxy.enabled) "مفعّل" else "مغلق") { onOpen(YazanSubRoute.MODELS) }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column {
                    SettingsRow("الأذونات وWireless ADB", "منح حقيقي • mDNS • Shizuku", if (adbConnected) "متصل" else "إعداد") { onOpen(YazanSubRoute.ADB) }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("الوضع الآمن (للبنوك والألعاب)", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("يعطّل Accessibility مؤقتاً", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(checked = safeMode, onCheckedChange = { onToggleSafeMode() })
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column {
                    SettingsRow(
                        "المظهر",
                        "الوضع الليلي / النهاري / النظام",
                        when (settings.themeMode) {
                            YazanThemeMode.DARK -> "ليلي"
                            YazanThemeMode.LIGHT -> "نهاري"
                            YazanThemeMode.SYSTEM -> "النظام"
                        },
                        onCycleTheme,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Material You", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("تناسق تلقائي مع ألوان النظام", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.dynamicColor, onCheckedChange = { onToggleDynamicColor() })
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column {
                    SettingsRow("تشخيص يزن الذاتي (Doctor)", "فحص الصلاحيات والمفاتيح والصوت", "‹") { onOpen(YazanSubRoute.DOCTOR) }
                    SettingsRow("النسخ الاحتياطي المشفّر", "Export / Import AES-256-GCM", "‹") { onOpen(YazanSubRoute.MODELS) }
                    SettingsRow("مساحة Operit المتقدمة", "MCP • Skills • Ubuntu • Shizuku", "فتح") { onOpenFullOperit() }
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(title: String, subtitle: String, trailing: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(trailing, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ModelsSubScreen(
    settings: YazanSettings,
    onSettingsUpdate: (YazanSettings) -> Unit,
    onPickLocalGguf: () -> Unit,
    onTestApiKey: (YazanApiKeyEntry, (String) -> Unit) -> Unit,
    onQuickConnectClipboard: ((String, Boolean) -> Unit) -> Unit,
    onFetchModelsForKey: (YazanApiKeyEntry, (List<String>, String?) -> Unit) -> Unit,
    onTryLocalNow: () -> Unit,
    onExportEncrypted: (String) -> String,
    onImportEncrypted: (String) -> String,
) {
    var showAddKey by remember { mutableStateOf(false) }
    var newKeyProvider by remember { mutableStateOf(YazanProviderType.DEEPSEEK) }
    var newKeyValue by remember { mutableStateOf("") }
    var newKeyModel by remember { mutableStateOf(YazanCloudClient.defaultModelFor(YazanProviderType.DEEPSEEK)) }
    var newKeyBaseUrl by remember { mutableStateOf(YazanProviderType.DEEPSEEK.defaultBaseUrl) }
    var quickStatus by remember { mutableStateOf<String?>(null) }
    val testResults = remember { mutableStateMapOf<String, String>() }
    val modelChoices = remember { mutableStateMapOf<String, List<String>>() }

    var proxyHost by remember { mutableStateOf(settings.proxy.host) }
    var proxyPort by remember { mutableStateOf(settings.proxy.port.toString()) }
    var backupPass by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    val installedModels = remember(settings.localGgufFileUri) { LocalGgufImporter.listInstalledModels() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ربط فوري بلمسة واحدة", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "انسخ مفتاحك (DeepSeek / OpenRouter / Groq / Gemini / OpenAI / Claude) واضغط الزر — سيتعرّف عليه يزن ويختبره ويحفظه تلقائياً.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            quickStatus = "جارٍ الكشف والاختبار..."
                            onQuickConnectClipboard { msg, ok ->
                                quickStatus = msg
                                if (ok) {
                                    // Reload handled by parent callback too
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("لصق المفتاح وربط تلقائي ⚡")
                    }
                    quickStatus?.let {
                        Text(
                            it,
                            fontSize = 12.sp,
                            color = if (it.startsWith("✓")) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("مفاتيح السحابة (Failover حقيقي)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        TextButton(onClick = { showAddKey = true }) { Text("+ إضافة") }
                    }
                    if (settings.apiKeys.isEmpty()) {
                        Text("أضف مفتاح DeepSeek أو OpenRouter أو Groq أو Gemini أو OpenAI أو Claude.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        settings.apiKeys.forEach { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${entry.provider.displayName} • ${entry.preferredModel.ifBlank { YazanCloudClient.defaultModelFor(entry.provider) }}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text(entry.label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            "نماذج",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable {
                                                testResults[entry.id] = "جارٍ جلب النماذج..."
                                                onFetchModelsForKey(entry) { list, err ->
                                                    if (err != null) {
                                                        testResults[entry.id] = "✗ $err"
                                                    } else {
                                                        modelChoices[entry.id] = list
                                                        testResults[entry.id] = "✓ اختر نموذجاً بالأسفل (${list.size})"
                                                    }
                                                }
                                            },
                                        )
                                        Text(
                                            "اختبار",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable {
                                                testResults[entry.id] = "جارٍ الاختبار..."
                                                onTestApiKey(entry) { msg -> testResults[entry.id] = msg }
                                            },
                                        )
                                        Text(
                                            "حذف",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.clickable {
                                                onSettingsUpdate(settings.copy(apiKeys = settings.apiKeys.filterNot { it.id == entry.id }))
                                            },
                                        )
                                    }
                                }
                                modelChoices[entry.id]?.takeIf { it.isNotEmpty() }?.let { choices ->
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        choices.forEach { m ->
                                            Surface(
                                                shape = CircleShape,
                                                color = if (entry.preferredModel == m) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.clickable {
                                                    val updatedList = settings.apiKeys.map {
                                                        if (it.id == entry.id) it.copy(preferredModel = m) else it
                                                    }
                                                    onSettingsUpdate(settings.copy(apiKeys = updatedList))
                                                },
                                            ) {
                                                Text(
                                                    m,
                                                    fontSize = 11.sp,
                                                    color = if (entry.preferredModel == m) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                testResults[entry.id]?.let { resultText ->
                                    Text(
                                        resultText,
                                        fontSize = 11.sp,
                                        color = if (resultText.startsWith("✓")) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("نموذج محلي (llama.cpp • GGUF)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (installedModels.isNotEmpty()) {
                            "النماذج المثبتة:\n" + installedModels.joinToString("\n") { "• ${it.name} (${it.length() / (1024 * 1024)} MB)" }
                        } else {
                            "اختر أي ملف .gguf من جهازك وسيُنسخ تلقائياً إلى مجلد llama.cpp ليعمل أوفلاين فعلياً."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onPickLocalGguf,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("استيراد ملف .gguf من الجهاز")
                    }
                    if (installedModels.isNotEmpty()) {
                        OutlinedButton(onClick = onTryLocalNow, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Text("اختبار النموذج المحلي الآن")
                        }
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("البروكسي الذكي (HTTP / SOCKS5)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Switch(
                            checked = settings.proxy.enabled,
                            onCheckedChange = { enabled ->
                                onSettingsUpdate(settings.copy(proxy = settings.proxy.copy(enabled = enabled)))
                            },
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = proxyHost,
                                onValueChange = {
                                    proxyHost = it
                                    onSettingsUpdate(settings.copy(proxy = settings.proxy.copy(host = it.trim())))
                                },
                                label = { Text("Host", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(2f),
                            )
                            OutlinedTextField(
                                value = proxyPort,
                                onValueChange = {
                                    proxyPort = it
                                    it.toIntOrNull()?.let { p ->
                                        onSettingsUpdate(settings.copy(proxy = settings.proxy.copy(port = p)))
                                    }
                                },
                                label = { Text("Port", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("نسخ احتياطي مشفّر (AES-256-GCM)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    OutlinedTextField(
                        value = backupPass,
                        onValueChange = { backupPass = it },
                        label = { Text("كلمة مرور التشفير", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { backupStatus = onExportEncrypted(backupPass) }, modifier = Modifier.weight(1f)) { Text("تصدير") }
                        Button(onClick = { backupStatus = onImportEncrypted(backupPass) }, modifier = Modifier.weight(1f)) { Text("استيراد") }
                    }
                    backupStatus?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }

    if (showAddKey) {
        AlertDialog(
            onDismissRequest = { showAddKey = false },
            title = { Text("إضافة مفتاح API") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        YazanProviderType.entries.forEach { p ->
                            Surface(
                                shape = CircleShape,
                                color = if (newKeyProvider == p) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    newKeyProvider = p
                                    newKeyModel = YazanCloudClient.defaultModelFor(p)
                                    newKeyBaseUrl = p.defaultBaseUrl
                                },
                            ) {
                                Text(
                                    p.displayName,
                                    fontSize = 11.sp,
                                    color = if (newKeyProvider == p) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newKeyValue,
                                onValueChange = {
                                    newKeyValue = it
                                    if (it.trim().length >= 4) {
                                        val auto = YazanKeyDetector.detectProvider(it)
                                        newKeyProvider = auto
                                        newKeyModel = YazanCloudClient.defaultModelFor(auto)
                                        newKeyBaseUrl = auto.defaultBaseUrl
                                    }
                                },
                                label = { Text("API Key (يتعرّف تلقائياً)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "احصل على مفتاح من: ${YazanKeyDetector.helpUrlFor(newKeyProvider)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            OutlinedTextField(
                                value = newKeyModel,
                                onValueChange = { newKeyModel = it },
                                label = { Text("Model Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = newKeyBaseUrl,
                                onValueChange = { newKeyBaseUrl = it },
                                label = { Text("Base URL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = newKeyValue.trim()
                    if (trimmed.isNotEmpty()) {
                        val entry = YazanApiKeyEntry(
                            id = UUID.randomUUID().toString(),
                            provider = newKeyProvider,
                            label = "مفتاح ${settings.apiKeys.size + 1}",
                            apiKey = trimmed,
                            baseUrl = newKeyBaseUrl.trim().ifEmpty { newKeyProvider.defaultBaseUrl },
                            preferredModel = newKeyModel.trim().ifEmpty { YazanCloudClient.defaultModelFor(newKeyProvider) },
                            supportsAudioStt = newKeyProvider == YazanProviderType.GROQ || newKeyProvider == YazanProviderType.GEMINI,
                            supportsImageGen = newKeyProvider == YazanProviderType.GEMINI || newKeyProvider == YazanProviderType.OPENAI,
                        )
                        onSettingsUpdate(settings.copy(apiKeys = settings.apiKeys + entry))
                    }
                    newKeyValue = ""
                    showAddKey = false
                }) { Text("حفظ واختبار") }
            },
            dismissButton = {
                TextButton(onClick = { showAddKey = false }) { Text("إلغاء") }
            },
        )
    }
}

@Composable
private fun AdbSubScreen(
    onRequestRuntimePermissions: () -> Unit,
    onRunSelfBootstrap: () -> Unit,
    onRescanMdns: () -> Unit,
    onStartOverlayBubble: () -> Unit,
    onOpenFullOperit: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by YazanStateBus.state.collectAsState()
    var snap by remember { mutableStateOf(YazanPermissions.snapshot(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                snap = YazanPermissions.snapshot(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. الأذونات الأساسية", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Button(
                        onClick = {
                            onRequestRuntimePermissions()
                            snap = YazanPermissions.snapshot(context)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("طلب أذونات المايكروفون والإشعارات")
                    }
                    PermActionRow("الظهور فوق التطبيقات (Overlay)", snap.overlayGranted) { YazanPermissions.openOverlaySettings(context) }
                    PermActionRow("إدارة جميع الملفات (PDF / GGUF)", snap.storageGranted) { YazanPermissions.openAllFilesSettings(context) }
                    PermActionRow("البطارية (غير مقيد لـ One UI)", snap.batteryUnrestricted) { YazanPermissions.openBatterySettings(context) }
                    PermActionRow("خدمة Accessibility", snap.accessibilityGranted) { YazanPermissions.openAccessibilitySettings(context) }
                    PermActionRow("قراءة الإشعارات بالخلفية", snap.notificationListenerGranted) { YazanPermissions.openNotificationListenerSettings(context) }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. التصحيح اللاسلكي (Wireless ADB)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (state.adbConnected) "✓ تم اكتشاف mDNS: ${state.adbEndpoint}"
                        else "افتح خيارات المطور وفعّل التصحيح اللاسلكي (أو اربط Shizuku من مساحة Operit).",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { YazanPermissions.openDeveloperSettings(context) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Text("خيارات المطور", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onRescanMdns, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Text("فحص mDNS", fontSize = 12.sp)
                        }
                    }
                    Button(onClick = onRunSelfBootstrap, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Text("تشغيل Self-Bootstrap (منح كل الصلاحيات)")
                    }
                    OutlinedButton(onClick = onStartOverlayBubble, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Text("تشغيل الفقاعة فوق كل التطبيقات")
                    }
                    OutlinedButton(onClick = onOpenFullOperit, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Text("فتح مركز صلاحيات Shizuku / ADB الكامل")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermActionRow(title: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(
            if (granted) "✓ ممنوح" else "تفعيل ‹",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (granted) Color(0xFF34D399) else MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun MaintenanceSubScreen(onRun: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ToolTile("🧹", "تنظيف الكاش المؤقت", "pm trim-caches 2000M", Modifier.fillMaxWidth()) { onRun("نظّف الكاش المؤقت") } }
        item { ToolTile("📋", "سجل الانهيارات (logcat)", "قراءة آخر 80 سطراً", Modifier.fillMaxWidth()) { onRun("افحص سبب انهيار التطبيقات") } }
        item { ToolTile("🔋", "ملخص البطارية", "dumpsys battery", Modifier.fillMaxWidth()) { onRun("حالة البطارية") } }
        item { ToolTile("🧠", "ملخص الرام", "dumpsys meminfo", Modifier.fillMaxWidth()) { onRun("ذاكرة الجهاز") } }
        item { ToolTile("🩺", "فحص يزن الذاتي", "Doctor", Modifier.fillMaxWidth()) { onRun("افحص نفسك") } }
    }
}

@Composable
private fun ReaderSubScreen(
    onSpeak: (String) -> Unit,
    onStopSpeak: () -> Unit,
    onSummarizePage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var doc by remember { mutableStateOf<YazanBookDocument?>(null) }
    var currentPage by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isReading by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            isLoading = true
            errorMsg = null
            scope.launch {
                val res = YazanPdfEngine.loadDocument(context, uri)
                isLoading = false
                res.onSuccess {
                    doc = it
                    currentPage = 0
                }.onFailure {
                    errorMsg = it.message ?: "فشل فتح الملف"
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (doc == null) {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("قارئ PDF وTXT الفعلي (PDFBox)", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text("اختر أي ملف PDF أو TXT من جهازك لاستخراج النص وقراءته صوتياً أو تلخيصه.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(
                        onClick = { picker.launch(arrayOf("application/pdf", "text/plain")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (isLoading) "جارٍ استخراج الصفحات..." else "اختيار ملف PDF أو TXT")
                    }
                    errorMsg?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                }
            }
        } else {
            val loaded = doc!!
            val pageText = loaded.pages.getOrElse(currentPage) { "" }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${loaded.title} (${currentPage + 1}/${loaded.totalPages})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    "ملف آخر",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { picker.launch(arrayOf("application/pdf", "text/plain")) },
                )
            }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(contentPadding = PaddingValues(16.dp)) {
                    item {
                        Text(pageText, fontSize = 14.sp, lineHeight = 24.sp)
                    }
                }
            }
            if (loaded.totalPages > 1) {
                Slider(
                    value = currentPage.toFloat(),
                    onValueChange = { currentPage = it.toInt().coerceIn(0, loaded.totalPages - 1) },
                    valueRange = 0f..(loaded.totalPages - 1).toFloat(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                Button(
                    onClick = {
                        if (isReading) {
                            onStopSpeak()
                            isReading = false
                        } else {
                            onSpeak(pageText)
                            isReading = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(if (isReading) "إيقاف القراءة" else "قراءة صوتية")
                }
                OutlinedButton(
                    onClick = { onSummarizePage(pageText) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("لخّص الصفحة")
                }
            }
        }
    }
}

@Composable
private fun DubbingSubScreen(
    initialBuffer: Float,
    onBufferChange: (Float) -> Unit,
    onTranslateSubtitle: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bufferSec by remember { mutableFloatStateOf(initialBuffer) }
    var videoInfo by remember { mutableStateOf<String?>(null) }
    var subtitleInput by remember { mutableStateOf("") }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val info = runCatching {
                    val retriever = MediaMetadataRetriever()
                    retriever.setDataSource(context, uri)
                    val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) ?: "?"
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT) ?: "?"
                    retriever.release()
                    val mins = durMs / 60000
                    val secs = (durMs / 1000) % 60
                    "الملف: ${uri.lastPathSegment?.substringAfterLast('/')}\nالمدة: ${mins}:${"%02d".format(secs)} • الدقة: ${w}x${h}"
                }.getOrElse { "تعذّر قراءة بيانات الفيديو: ${it.message}" }
                withContext(Dispatchers.Main) { videoInfo = info }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("تأخير المزامنة (Buffer): ${"%.1f".format(bufferSec)} ثوانٍ", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Slider(
                        value = bufferSec,
                        onValueChange = {
                            bufferSec = it
                            onBufferChange(it)
                        },
                        valueRange = 2f..8f,
                    )
                    Button(
                        onClick = { videoPicker.launch(arrayOf("video/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("اختيار ملف فيديو من الجهاز")
                    }
                    videoInfo?.let {
                        Text(it, fontSize = 12.sp, color = Color(0xFF34D399))
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ترجمة نص/حوار للدبلجة الفورية", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    OutlinedTextField(
                        value = subtitleInput,
                        onValueChange = { subtitleInput = it },
                        placeholder = { Text("ألصق مقطع SRT أو جملة إنجليزية...") },
                        modifier = Modifier.fillMaxWidth().height(100.dp),
                    )
                    Button(
                        onClick = { if (subtitleInput.isNotBlank()) onTranslateSubtitle(subtitleInput) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("ترجم وجهّز للدبلجة")
                    }
                }
            }
        }
    }
}

@Composable
private fun DoctorSubScreen(onFixPermissions: () -> Unit) {
    val context = LocalContext.current
    val items = remember { YazanDoctor.run(context) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items) { item ->
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.titleAr, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(item.detailAr, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = if (item.ok) "✓" else "!",
                        fontWeight = FontWeight.Bold,
                        color = if (item.ok) Color(0xFF34D399) else Color(0xFFF59E0B),
                    )
                }
            }
        }
        item {
            Button(
                onClick = onFixPermissions,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("إصلاح الأذونات الناقصة")
            }
        }
    }
}
