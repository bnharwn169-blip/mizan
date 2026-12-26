package com.yazan.core.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai.assistance.operit.R
import com.yazan.core.config.YazanApiKeyEntry
import com.yazan.core.config.YazanBackupCrypto
import com.yazan.core.config.YazanConfig
import com.yazan.core.config.YazanProviderType
import com.yazan.core.config.YazanSettings
import com.yazan.core.config.YazanThemeMode
import com.yazan.core.safety.SafeModeController
import com.yazan.core.safety.YazanDoctor
import com.yazan.core.state.YazanStateBus
import com.yazan.core.tools.ClipboardTool
import com.yazan.core.ui.bubble.BorderlessRobotBubble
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

/**
 * Calm, borderless Yazan v2 Compose shell strictly matching approved yazan_ui_v2.html:
 * - Exactly 3 bottom tabs: يزن / الأدوات / الإعدادات
 * - Zero cluttered chips or heavy borders
 * - All advanced tools remain accessible via voice/command without opening these views
 */
@Composable
fun YazanShell(
    onSendCommand: (String) -> Unit,
    onStartVoice: () -> Unit,
    onPickLocalGguf: () -> Unit,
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (subRoute != YazanSubRoute.NONE) {
                            Text(
                                text = "›",
                                fontSize = 22.sp,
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
                                YazanSubRoute.ADB -> "Wireless ADB والأذونات"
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
                            onRunSelfBootstrap = onRunSelfBootstrap,
                            onRescanMdns = onRescanMdns,
                        )
                        subRoute == YazanSubRoute.MAINTENANCE -> MaintenanceSubScreen(
                            onRun = { cmd -> onSendCommand(cmd) },
                        )
                        subRoute == YazanSubRoute.READER -> ReaderSubScreen(
                            onSummarize = { onSendCommand("لخّص الصفحة الحالية") },
                        )
                        subRoute == YazanSubRoute.DUBBING -> DubbingSubScreen(
                            initialBuffer = settings.defaultDubBufferSeconds,
                            onBufferChange = { value ->
                                settings = settings.copy(defaultDubBufferSeconds = value)
                                config.save(settings)
                            },
                        )
                        subRoute == YazanSubRoute.DOCTOR -> DoctorSubScreen()
                        currentTab == YazanMainTab.HOME -> HomeTabContent(
                            lastDigest = state.lastVoiceDigest,
                            inputText = inputText,
                            onInputChange = { inputText = it },
                            onSend = {
                                val text = inputText.trim()
                                if (text.isNotEmpty()) {
                                    inputText = ""
                                    onSendCommand(text)
                                }
                            },
                            onStartVoice = onStartVoice,
                        )
                        currentTab == YazanMainTab.TOOLS -> ToolsTabContent(
                            onOpen = { subRoute = it },
                            onOpenWorkspace = onOpenFullOperit,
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
                        )
                    }
                }
            }

            // Borderless floating robot bubble inside shell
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
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = if (currentTab == YazanMainTab.HOME && subRoute == YazanSubRoute.NONE) 82.dp else 16.dp),
            )
        }
    }
}

@Composable
private fun HomeTabContent(
    lastDigest: String?,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStartVoice: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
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
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "قل «يزن» أو اكتب أي أمر",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!lastDigest.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(22.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = lastDigest,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        // Single calm pill input bar
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onStartVoice),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("🎤", fontSize = 14.sp)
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
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onSend),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("↑", fontSize = 16.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ToolsTabContent(
    onOpen: (YazanSubRoute) -> Unit,
    onOpenWorkspace: () -> Unit,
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
                ToolTile("📚", "قراءة الكتب", "PDF / EPUB في الخلفية", Modifier.weight(1f)) { onOpen(YazanSubRoute.READER) }
                ToolTile("🎧", "الدبلجة", "متزامنة أو لملف فيديو", Modifier.weight(1f)) { onOpen(YazanSubRoute.DUBBING) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolTile("💻", "الطرفية والأكواد", "بيئة Operit / Ubuntu", Modifier.weight(1f), onOpenWorkspace)
                ToolTile("🩺", "صيانة خفيفة", "كاش، انهيارات، بطارية", Modifier.weight(1f)) { onOpen(YazanSubRoute.MAINTENANCE) }
            }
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
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(
                text = "كل أداة هنا تُشغَّل أيضاً بالأمر الصوتي «يزن» مباشرة دون فتح هذه الشاشة.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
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
                    SettingsRow("النماذج والمفاتيح", "سحابي، أي GGUF محلي، تبديل تلقائي", "‹") { onOpen(YazanSubRoute.MODELS) }
                    SettingsRow("البروكسي المدمج", "HTTP / SOCKS5 (توجيه ذكي)", if (settings.proxy.enabled) "مفعّل" else "مغلق") { onOpen(YazanSubRoute.MODELS) }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column {
                    SettingsRow("Wireless ADB والأذونات", "اتصال تلقائي mDNS بدون Shizuku", if (adbConnected) "متصل" else "إعداد") { onOpen(YazanSubRoute.ADB) }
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
    onExportEncrypted: (String) -> String,
    onImportEncrypted: (String) -> String,
) {
    var showAddKey by remember { mutableStateOf(false) }
    var newKeyProvider by remember { mutableStateOf(YazanProviderType.OPENROUTER) }
    var newKeyValue by remember { mutableStateOf("") }
    var hfUrlInput by remember { mutableStateOf(settings.localGgufHfUrl) }
    var proxyHost by remember { mutableStateOf(settings.proxy.host) }
    var proxyPort by remember { mutableStateOf(settings.proxy.port.toString()) }
    var backupPass by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("نموذج محلي (اختيارك الحر)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (settings.localGgufFileUri.isNotBlank()) "الملف المختار: ${settings.localGgufFileUri.substringAfterLast('/')}"
                        else "لا يوجد نموذج مفروض. اختر أي ملف .gguf من جهازك أو ألصق رابط Hugging Face.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onPickLocalGguf,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("اختيار ملف .gguf من الجهاز")
                    }
                    OutlinedTextField(
                        value = hfUrlInput,
                        onValueChange = {
                            hfUrlInput = it
                            onSettingsUpdate(settings.copy(localGgufHfUrl = it.trim()))
                        },
                        label = { Text("رابط Hugging Face (اختياري)", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("مفاتيح السحابة (Failover لا محدود)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        TextButton(onClick = { showAddKey = true }) { Text("+ إضافة") }
                    }
                    if (settings.apiKeys.isEmpty()) {
                        Text("لم تُضف مفاتيح بعد. يدعم OpenRouter وDeepSeek وGroq وQwen وGemini وOpenAI وClaude.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        settings.apiKeys.forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${entry.provider.displayName} • ${entry.label}", fontSize = 12.sp)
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
                                modifier = Modifier.clickable { newKeyProvider = p },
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
                    OutlinedTextField(
                        value = newKeyValue,
                        onValueChange = { newKeyValue = it },
                        label = { Text("API Key") },
                        singleLine = true,
                    )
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
                            supportsAudioStt = newKeyProvider == YazanProviderType.GROQ || newKeyProvider == YazanProviderType.GEMINI,
                            supportsImageGen = newKeyProvider == YazanProviderType.GEMINI || newKeyProvider == YazanProviderType.OPENAI,
                        )
                        onSettingsUpdate(settings.copy(apiKeys = settings.apiKeys + entry))
                    }
                    newKeyValue = ""
                    showAddKey = false
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { showAddKey = false }) { Text("إلغاء") }
            },
        )
    }
}

@Composable
private fun AdbSubScreen(
    onRunSelfBootstrap: () -> Unit,
    onRescanMdns: () -> Unit,
) {
    val state by YazanStateBus.state.collectAsState()
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("اتصال Wireless ADB المدمج (بدون Shizuku)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                    if (state.adbConnected) "متصل عبر mDNS: ${state.adbEndpoint}" else "بعد الاقتران الأول (6 أرقام)، يعيد يزن الاتصال تلقائياً عند وجود Wi-Fi.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onRunSelfBootstrap,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("منح جميع الأذونات تلقائياً (Self-Bootstrap)")
                }
                Button(
                    onClick = onRescanMdns,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("إعادة فحص منفذ mDNS")
                }
            }
        }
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
        item { ToolTile("🛡️", "تدقيق الخصوصية (AppOps)", "فحص وسحب الأذونات", Modifier.fillMaxWidth()) { onRun("دقّق أذونات الخصوصية") } }
    }
}

@Composable
private fun ReaderSubScreen(onSummarize: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("قارئ الكتب والـ PDF في الخلفية", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("يدعم PDF / EPUB / TXT / DOCX وقراءة الشاشة مع تقليب الصفحات تلقائياً.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onSummarize, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text("لخّص الصفحة الحالية")
                }
            }
        }
    }
}

@Composable
private fun DubbingSubScreen(initialBuffer: Float, onBufferChange: (Float) -> Unit) {
    var bufferSec by remember { mutableFloatStateOf(initialBuffer) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("تأخير المزامنة (Buffer): ${"%.1f".format(bufferSec)} ثوانٍ", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Slider(
                    value = bufferSec,
                    onValueChange = {
                        bufferSec = it
                        onBufferChange(it)
                    },
                    valueRange = 2f..8f,
                )
                Text("يسبق الصوت الفيديو ليتم تفريغه وترجمته ودبلجته ثم يُعرضان معاً بدقة.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DoctorSubScreen() {
    val context = LocalContext.current
    val items = remember { YazanDoctor.run(context) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEach { item ->
            item {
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
        }
    }
}
