package com.mizan.care

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mizan.care.core.PrivilegeMode
import com.mizan.care.modules.AppCategory
import com.mizan.care.modules.AppEntry
import com.mizan.care.modules.AppManagerModule
import com.mizan.care.modules.LocalizationModule
import com.mizan.care.modules.ModesModule
import com.mizan.care.modules.NetworkModule
import com.mizan.care.modules.StorageAnalyzerModule
import com.mizan.care.ui.MizanViewModel
import com.mizan.care.ui.theme.MizanAmber
import com.mizan.care.ui.theme.MizanRed
import com.mizan.care.ui.theme.MizanTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MizanViewModel = viewModel()
            val isDark by vm.isDarkTheme.collectAsState()
            MizanTheme(darkTheme = isDark) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MizanRootScreen(vm = vm, isDark = isDark)
                }
            }
        }
    }
}

private data class NavTab(val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MizanRootScreen(vm: MizanViewModel, isDark: Boolean) {
    val cs = MaterialTheme.colorScheme
    val tabs = listOf(
        NavTab("الرئيسية", Icons.Default.Dashboard),
        NavTab("التخزين", Icons.Default.Storage),
        NavTab("الأوضاع", Icons.Default.Speed),
        NavTab("الأدوات", Icons.Default.Tune),
        NavTab("التطبيقات", Icons.Default.Apps)
    )
    var selectedTab by remember { mutableIntStateOf(0) }
    val busy by vm.busy.collectAsState()
    val banner by vm.statusBanner.collectAsState()
    val privilegeMode by vm.privilegeMode.collectAsState()

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background),
                title = {
                    Column {
                        Text(
                            "ميزان",
                            color = cs.onBackground,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp
                        )
                        Text(
                            "منصة الصيانة الذكية الشاملة",
                            color = cs.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { vm.toggleTheme() }) {
                        Icon(
                            if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "تبديل المظهر",
                            tint = cs.primary
                        )
                    }
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = cs.primary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(12.dp))
                    } else {
                        IconButton(onClick = { vm.refreshAll() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث", tint = cs.primary)
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = cs.surface, tonalElevation = 4.dp) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = cs.primary,
                            selectedTextColor = cs.primary,
                            indicatorColor = cs.primaryContainer,
                            unselectedIconColor = cs.onSurfaceVariant,
                            unselectedTextColor = cs.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp)
        ) {
            PrivilegeBanner(privilegeMode, vm)

            AnimatedVisibility(visible = banner != null) {
                banner?.let { res ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (res.ok) cs.primaryContainer else cs.errorContainer
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (res.ok) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (res.ok) cs.primary else cs.error
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    res.message,
                                    color = if (res.ok) cs.onPrimaryContainer else cs.onErrorContainer,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                if (res.detail.isNotBlank()) {
                                    Text(
                                        res.detail.take(360),
                                        color = if (res.ok) cs.onPrimaryContainer.copy(alpha = 0.85f) else cs.onErrorContainer,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IconButton(onClick = { vm.clearBanner() }) {
                                Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    0 -> DashboardTab(vm)
                    1 -> StorageTab(vm)
                    2 -> ModesAndPerformanceTab(vm)
                    3 -> ToolsHubTab(vm)
                    4 -> AppsAndRollbackTab(vm)
                }
            }
        }
    }
}

@Composable
private fun PrivilegeBanner(mode: PrivilegeMode, vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val (dotColor, title, subtitle) = when (mode) {
        PrivilegeMode.SHIZUKU_READY -> Triple(
            cs.primary,
            "صلاحية الصيانة العميقة مفعّلة (Shizuku)",
            "جميع وحدات التخزين، التعريب، الشبكة، الأوضاع، الخصوصية والأعطال جاهزة."
        )
        PrivilegeMode.SHIZUKU_NEEDS_PERMISSION -> Triple(
            MizanAmber,
            "Shizuku يعمل — اضغط لمنح الإذن",
            "الموافقة مطلوبة مرة واحدة فقط لفتح الصيانة الكاملة."
        )
        PrivilegeMode.SHIZUKU_NOT_RUNNING, PrivilegeMode.STANDARD_ONLY -> Triple(
            MizanAmber,
            "وضع الفحص الأساسي فقط",
            "فعّل التصحيح اللاسلكي وشغّل Shizuku لفتح جميع أدوات الصيانة بدون كمبيوتر."
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(subtitle, color = cs.onSurfaceVariant, fontSize = 11.sp)
                }
                if (mode == PrivilegeMode.SHIZUKU_NEEDS_PERMISSION) {
                    Button(onClick = { vm.requestShizukuPermission() }) {
                        Text("منح الإذن", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
            if (mode != PrivilegeMode.SHIZUKU_READY && mode != PrivilegeMode.SHIZUKU_NEEDS_PERMISSION) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { vm.openDeveloperOptions(ctx) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("خيارات المطور", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { vm.openShizukuApp(ctx) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("فتح Shizuku", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = { vm.refreshAll() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("إعادة فحص", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardTab(vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val diag by vm.diagnostics.collectAsState()
    val battery by vm.batteryReport.collectAsState()
    val activeModeId by vm.activeModeId.collectAsState()
    val activeModeTitle = remember(activeModeId) {
        ModesModule.presets.firstOrNull { it.id == activeModeId }?.title ?: "الوضع المتوازن"
    }
    val scoreColor = when {
        diag.healthScore >= 85 -> cs.primary
        diag.healthScore >= 65 -> MizanAmber
        else -> MizanRed
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("مؤشر صحة الهاتف", color = cs.onSurfaceVariant, fontSize = 12.sp)
                            Text(
                                "${diag.healthScore} / 100",
                                color = scoreColor,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 32.sp
                            )
                            Text(
                                "${diag.model} • ${diag.androidVersion}",
                                color = cs.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "الوضع النشط: $activeModeTitle",
                                color = cs.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { diag.healthScore / 100f },
                        color = scoreColor,
                        trackColor = cs.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.runQuickMaintenance() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("صيانة شاملة", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { vm.shareMaintenanceReport(ctx) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("مشاركة التقرير", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    modifier = Modifier.weight(1f),
                    title = "البطارية",
                    value = if (battery.levelPercent >= 0) "${battery.levelPercent}%" else "--",
                    sub = "${battery.temperatureC}°C • ${battery.currentMa} mA"
                )
                MetricCard(
                    modifier = Modifier.weight(1f),
                    title = "الرام",
                    value = "${diag.memory.usedPercent}%",
                    sub = "متاح ${diag.memory.availableMb} MB"
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    modifier = Modifier.weight(1f),
                    title = "التخزين",
                    value = "${diag.storage.usedPercent}%",
                    sub = "متاح ${"%.1f".format(diag.storage.freeGb)} GB"
                )
                MetricCard(
                    modifier = Modifier.weight(1f),
                    title = "الشبكة",
                    value = if (diag.pingMs >= 0) "${diag.pingMs} ms" else "غير متصل",
                    sub = diag.networkOperator
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                        Text("مختبر البطارية الحي", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Text(
                        "المصدر: ${battery.chargeSource} • الجهد: ${battery.voltageMv} mV • القدرة: ${"%.2f".format(battery.powerWatts)} W • الصحة: ${battery.healthLabel}",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    if (battery.topDrainers.isNotEmpty()) {
                        Text("أكثر الجهات استنزافاً للطاقة:", color = cs.onSurface, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        battery.topDrainers.take(4).forEach { drainer ->
                            Text(
                                "• ${drainer.label}: ~${"%.0f".format(drainer.mahEstimate)} mAh",
                                color = cs.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("نتائج الفحص التلقائي", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    if (diag.issues.isEmpty()) {
                        Text("ممتاز — لا توجد مشاكل حرجة حالياً.", color = cs.primary, fontSize = 13.sp)
                    } else {
                        diag.issues.forEach { issue ->
                            Text("• $issue", color = MizanAmber, fontSize = 12.sp)
                        }
                    }
                    Text("اللغة: ${diag.currentLocale} • WebView: ${diag.webViewInfo}", color = cs.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun MetricCard(modifier: Modifier = Modifier, title: String, value: String, sub: String) {
    val cs = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, color = cs.onSurfaceVariant, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, color = cs.onSurface, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            Text(sub, color = cs.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StorageTab(vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val report by vm.storageReport.collectAsState()
    var showLargeFiles by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (report.totalBytes == 0L) vm.scanStorage()
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تحليل التخزين العميق", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "المستخدم: ${StorageAnalyzerModule.formatBytes(report.usedBytes)} (${report.usedPercent}%)",
                            color = cs.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "المتاح: ${StorageAnalyzerModule.formatBytes(report.freeBytes)}",
                            color = cs.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { report.usedPercent / 100f },
                        color = if (report.usedPercent >= 88) MizanRed else cs.primary,
                        trackColor = cs.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(8.dp))
                    )
                    if (report.totalCacheBytes > 0L) {
                        Text(
                            "الكاش القابل للاستعادة فوراً: ${StorageAnalyzerModule.formatBytes(report.totalCacheBytes)}",
                            color = cs.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { vm.clearCaches() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مسح الكاش", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { vm.scanStorage() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("تحليل الآن", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { StorageAnalyzerModule.openSystemStorageSettings(ctx) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("إعدادات النظام", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { showLargeFiles = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!showLargeFiles) cs.primary else cs.surfaceVariant,
                        contentColor = if (!showLargeFiles) cs.onPrimary else cs.onSurface
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("أكبر التطبيقات (${report.topApps.size})", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = { showLargeFiles = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showLargeFiles) cs.primary else cs.surfaceVariant,
                        contentColor = if (showLargeFiles) cs.onPrimary else cs.onSurface
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("الملفات الضخمة (${report.largeFiles.size})", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
            }
        }

        if (!showLargeFiles) {
            if (report.topApps.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = cs.surface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (report.viaShizuku) "لا توجد بيانات أحجام متاحة حالياً." else "فعّل Shizuku واضغط «تحليل الآن» لعرض حجم كل تطبيق وكاشه وبياناته بالتفصيل.",
                            color = cs.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(report.topApps, key = { it.packageName }) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = cs.surface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { StorageAnalyzerModule.openAppStorageSettings(ctx, item.packageName) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "تطبيق: ${StorageAnalyzerModule.formatBytes(item.appBytes)} • بيانات: ${StorageAnalyzerModule.formatBytes(item.dataBytes)} • كاش: ${StorageAnalyzerModule.formatBytes(item.cacheBytes)}",
                                    color = cs.onSurfaceVariant,
                                    fontSize = 10.sp
                                )
                            }
                            Text(
                                StorageAnalyzerModule.formatBytes(item.totalBytes),
                                color = cs.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        } else {
            if (report.largeFiles.isEmpty()) {
                item {
                    Text(
                        "لم يتم العثور على ملفات أكبر من 15MB في المجلدات العامة القابلة للقراءة.",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                items(report.largeFiles, key = { it.path }) { f ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = cs.surface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(f.name, color = cs.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${f.category} • ${f.path}", color = cs.onSurfaceVariant, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                StorageAnalyzerModule.formatBytes(f.sizeBytes),
                                color = MizanAmber,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModesAndPerformanceTab(vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    val activeAnim by vm.activeAnimScale.collectAsState()
    val activeModeId by vm.activeModeId.collectAsState()
    var showModes by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { showModes = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (showModes) cs.primary else cs.surfaceVariant,
                    contentColor = if (showModes) cs.onPrimary else cs.onSurface
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("أوضاع الاستخدام (${ModesModule.presets.size})", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            Button(
                onClick = { showModes = false },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!showModes) cs.primary else cs.surfaceVariant,
                    contentColor = if (!showModes) cs.onPrimary else cs.onSurface
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("أدوات الأداء", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }

        if (showModes) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 14.dp)
            ) {
                item {
                    Text(
                        "ملاحظة: يمكنك إضافة مربع «وضع ميزان» في شريط الإشعارات السريع لتبديل الوضع بدون فتح التطبيق.",
                        color = cs.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
                items(ModesModule.presets, key = { it.id }) { mode ->
                    val isSelected = activeModeId == mode.id
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) cs.primaryContainer else cs.surface
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.activateMode(mode) }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(mode.title, color = if (isSelected) cs.onPrimaryContainer else cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                if (isSelected) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = "مفعّل", tint = cs.primary, modifier = Modifier.size(18.dp))
                                        Text("مفعّل", color = cs.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Text("تفعيل", color = cs.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(mode.summary, color = if (isSelected) cs.onPrimaryContainer.copy(alpha = 0.85f) else cs.onSurfaceVariant, fontSize = 12.sp)
                            mode.actions.forEach { act ->
                                Text("• $act", color = if (isSelected) cs.onPrimaryContainer else cs.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 14.dp)
            ) {
                item {
                    ActionCard(
                        title = "مسح كاش جميع التطبيقات",
                        description = "ينفّذ pm trim-caches 100G لتحرير مساحة التخزين من الملفات المؤقتة بأمان.",
                        buttonText = "مسح الكاش",
                        onClick = { vm.clearCaches() }
                    )
                }
                item {
                    ActionCard(
                        title = "تحسين وتسريع التطبيقات (ART)",
                        description = "يعيد تجميع وتنظيم التطبيقات (bg-dexopt-job) لتقليل التهنيج بعد التحديثات.",
                        buttonText = "تشغيل التحسين",
                        onClick = { vm.runArtOpt() }
                    )
                }
                item {
                    ActionCard(
                        title = "إيقاف العمليات العالقة",
                        description = "ينهي العمليات المؤقتة في الخلفية (am kill-all) لتفريغ الرام.",
                        buttonText = "تنظيف الرام",
                        onClick = { vm.killBg() }
                    )
                }
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = cs.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("سرعة الرسوميات والأنيميشن", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("0.5" to "سريع 0.5x", "1.0" to "طبيعي 1.0x", "0.0" to "فوري 0x").forEach { (value, label) ->
                                    val selected = activeAnim == value
                                    Button(
                                        onClick = { vm.setAnimationScale(value) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (selected) cs.primary else cs.surfaceVariant,
                                            contentColor = if (selected) cs.onPrimary else cs.onSurface
                                        ),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    ActionCard(
                        title = "إعادة ضبط أبعاد وكثافة الشاشة",
                        description = "يصلح مشاكل حجم الشاشة أو DPI المعدّل ويعيدها للوضع المصنعي (wm reset).",
                        buttonText = "إعادة ضبط",
                        onClick = { vm.resetDisplay() }
                    )
                }
            }
        }
    }
}

private enum class ToolsSubTab(val label: String) {
    NETWORK("الشبكة وAPN"),
    LOCALE("التعريب"),
    PRIVACY("الخصوصية"),
    CRASHES("طبيب الأعطال")
}

@Composable
private fun ToolsHubTab(vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    var activeSub by remember { mutableStateOf(ToolsSubTab.NETWORK) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ToolsSubTab.entries) { sub ->
                FilterChip(
                    selected = activeSub == sub,
                    onClick = { activeSub = sub },
                    label = { Text(sub.label, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = cs.primaryContainer,
                        selectedLabelColor = cs.primary,
                        containerColor = cs.surface,
                        labelColor = cs.onSurfaceVariant
                    )
                )
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            when (activeSub) {
                ToolsSubTab.NETWORK -> NetworkSection(vm)
                ToolsSubTab.LOCALE -> LocalizationSection(vm)
                ToolsSubTab.PRIVACY -> PrivacySection(vm)
                ToolsSubTab.CRASHES -> CrashDoctorSection(vm)
            }
        }
    }
}

@Composable
private fun NetworkSection(vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val activeDnsId by vm.activeDnsId.collectAsState()
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إصلاح الشبكة السريع", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.refreshCellular() }, modifier = Modifier.weight(1f)) {
                            Text("إنعاش الشريحة", fontSize = 12.sp, maxLines = 1)
                        }
                        Button(onClick = { vm.restartWifi() }, modifier = Modifier.weight(1f)) {
                            Text("إعادة الواي فاي", fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.testNetwork() }, modifier = Modifier.weight(1f)) {
                            Text("فحص Ping", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(onClick = { vm.openRadioInfo(ctx) }, modifier = Modifier.weight(1f)) {
                            Text("4G / 5G المخفية", fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    OutlinedButton(onClick = { vm.openApnSettings(ctx) }, modifier = Modifier.fillMaxWidth()) {
                        Text("فتح إعدادات نقاط الوصول (APN)")
                    }
                }
            }
        }
        item { Text("إعدادات DNS الخاص", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        items(NetworkModule.dnsPresets) { preset ->
            val isSelected = activeDnsId == preset.id
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) cs.primaryContainer else cs.surface
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().clickable { vm.applyDns(preset) }
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preset.label, color = if (isSelected) cs.onPrimaryContainer else cs.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(preset.description, color = if (isSelected) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant, fontSize = 11.sp)
                    }
                    if (isSelected) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "مفعّل", tint = cs.primary, modifier = Modifier.size(20.dp))
                    } else {
                        Text("تطبيق", color = cs.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
        item { Text("قاعدة بيانات APN الجاهزة (اضغط للنسخ)", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        items(NetworkModule.apnPresets) { apn ->
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().clickable { NetworkModule.copyApnToClipboard(ctx, apn) }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("${apn.country} — ${apn.carrier}", color = cs.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("APN: ${apn.apn} • الاسم: ${apn.name}", color = cs.primary, fontSize = 12.sp)
                    Text(apn.notes, color = cs.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun LocalizationSection(vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val activeLocale by vm.activeLocaleTag.collectAsState()
    var selectedTag by remember(activeLocale) { mutableStateOf(activeLocale.ifBlank { "ar-SA" }) }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("التعريب وتفعيل اللغة العربية", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "إذا كانت العربية محذوفة من قوائم الروم نفسها، استخدم زر «تعريب جميع التطبيقات» ليفرض العربية على واتساب وتليجرام ويوتيوب وتطبيقات جوجل مباشرة (Android 13+).",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.grantLocalePermission() }, modifier = Modifier.weight(1f)) {
                            Text("منح الصلاحية", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(onClick = { vm.openLanguageSettings(ctx) }, modifier = Modifier.weight(1f)) {
                            Text("إعدادات اللغة", fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    Button(
                        onClick = { vm.applyLocaleToAllApps(selectedTag) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تعريب جميع التطبيقات ($selectedTag) — Android 13+", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
        items(LocalizationModule.presets) { preset ->
            val isSelected = activeLocale.equals(preset.tag, ignoreCase = true) ||
                (activeLocale.isBlank() && selectedTag == preset.tag)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) cs.primaryContainer else cs.surface
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().clickable {
                    selectedTag = preset.tag
                    vm.applyLocale(preset.tag)
                }
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preset.label, color = if (isSelected) cs.onPrimaryContainer else cs.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("${preset.tag} • ${preset.description}", color = if (isSelected) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant, fontSize = 11.sp)
                    }
                    if (isSelected) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "مفعّل", tint = cs.primary, modifier = Modifier.size(20.dp))
                    } else {
                        Text("تفعيل", color = cs.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacySection(vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    val items by vm.privacyItems.collectAsState()

    LaunchedEffect(Unit) {
        if (items.isEmpty()) vm.scanPrivacy()
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تدقيق الخصوصية والأذونات (AppOps)", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("يكشف التطبيقات التي تملك كاميرا/ميكروفون/موقع/رسائل مع زر سحب فوري.", color = cs.onSurfaceVariant, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { vm.scanPrivacy() }) {
                        Text("فحص", fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
        if (items.isEmpty()) {
            item {
                Text("اضغط «فحص» أو لا توجد أذونات حساسة ممنوحة لتطبيقات المستخدم.", color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
            }
        } else {
            items(items, key = { "${it.packageName}:${it.permission}" }) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = cs.surface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.appLabel, color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("يمتلك إذن: ${item.labelAr}", color = MizanAmber, fontSize = 11.sp)
                            Text(item.packageName, color = cs.onSurfaceVariant, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { vm.revokePrivacyPermission(item) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("سحب", color = cs.error, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CrashDoctorSection(vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val report by vm.crashReport.collectAsState()

    LaunchedEffect(Unit) {
        if (!report.viaShizuku) vm.scanCrashes()
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.BugReport, contentDescription = null, tint = cs.primary)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("طبيب الأعطال والانهيارات", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("يحلل exit-info وسجل logcat crash لتحديد التطبيق المسبب للتجميد.", color = cs.onSurfaceVariant, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { vm.scanCrashes() }) {
                        Text("فحص", fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
        if (report.exitItems.isEmpty()) {
            item {
                Text(
                    if (report.viaShizuku) "ممتاز — لم يتم رصد انهيارات حديثة للتطبيقات." else "فعّل Shizuku واضغط «فحص» لقراءة سجل الأعطال الكامل.",
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            items(report.exitItems, key = { "${it.packageName}:${it.reason}" }) { crash ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = cs.surface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(crash.packageName, color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(crash.summary, color = cs.error, fontSize = 11.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { vm.forceStop(crash.packageName) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) { Text("إيقاف", fontSize = 10.sp) }
                            OutlinedButton(
                                onClick = { StorageAnalyzerModule.openAppStorageSettings(ctx, crash.packageName) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) { Text("إعدادات", fontSize = 10.sp) }
                        }
                    }
                }
            }
        }
        if (report.logcatSnippet.isNotBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = cs.surfaceVariant),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("مقتطف سجل الانهيارات (Logcat):", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(report.logcatSnippet.take(1200), color = cs.onSurfaceVariant, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionCard(title: String, description: String, buttonText: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(description, color = cs.onSurfaceVariant, fontSize = 12.sp)
            Button(onClick = onClick) { Text(buttonText) }
        }
    }
}

private enum class AppFilterTab(val label: String) {
    BLOATWARE("آمنة للتعطيل"),
    USER("تطبيقاتي"),
    OPTIONAL("نظام اختياري"),
    DISABLED("المعطّلة"),
    ALL("الكل (متقدم)")
}

@Composable
private fun AppsAndRollbackTab(vm: MizanViewModel) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val apps by vm.apps.collectAsState()
    val rollbacks by vm.rollbacks.collectAsState()
    var showRollback by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AppFilterTab.USER) }
    var confirmDisable by remember { mutableStateOf<AppEntry?>(null) }

    val bloatCount = remember(apps) { apps.count { it.category == AppCategory.BLOATWARE_SAFE } }
    val hiddenCoreCount = remember(apps) { apps.count { it.category == AppCategory.SYSTEM_CORE } }
    val visibleCount = remember(apps) { apps.size - hiddenCoreCount }

    confirmDisable?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDisable = null },
            containerColor = cs.surface,
            title = { Text("تأكيد تعطيل ${target.label}", color = cs.onSurface, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(target.noteAr, color = cs.primary, fontSize = 13.sp)
                    Text(
                        "سيتم تعطيل التطبيق للمستخدم الحالي فقط بدون حذف بياناته، ويمكنك استرجاعه بضغطة واحدة من خانة «التراجع».",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Text(target.packageName, color = cs.onSurfaceVariant, fontSize = 10.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.disableApp(target)
                        confirmDisable = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MizanAmber)
                ) {
                    Text("تعطيل الآن", color = Color(0xFF1F1600), maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisable = null }) {
                    Text("إلغاء", color = cs.onSurfaceVariant, maxLines = 1)
                }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { showRollback = false },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!showRollback) cs.primary else cs.surfaceVariant,
                    contentColor = if (!showRollback) cs.onPrimary else cs.onSurface
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("التطبيقات ($visibleCount)", maxLines = 1, softWrap = false, fontSize = 12.sp)
            }
            Button(
                onClick = { showRollback = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (showRollback) cs.primary else cs.surfaceVariant,
                    contentColor = if (showRollback) cs.onPrimary else cs.onSurface
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("التراجع (${rollbacks.size})", maxLines = 1, softWrap = false, fontSize = 12.sp)
            }
        }

        if (showRollback) {
            OutlinedButton(
                onClick = { vm.exportBackupJson(ctx) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("تصدير نسخة احتياطية لسجل التعديلات (JSON)")
            }
            if (rollbacks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("لا توجد تغييرات مسجّلة للتراجع عنها حالياً.", color = cs.onSurfaceVariant)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(rollbacks, key = { it.id }) { entry ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = cs.surface),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, color = cs.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    Text(entry.category, color = cs.onSurfaceVariant, fontSize = 11.sp)
                                }
                                Button(
                                    onClick = { vm.undoEntry(entry) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("تراجع", fontSize = 11.sp, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AppFilterTab.entries) { tab ->
                    val label = if (tab == AppFilterTab.BLOATWARE && bloatCount > 0) {
                        "${tab.label} ($bloatCount)"
                    } else {
                        tab.label
                    }
                    FilterChip(
                        selected = activeFilter == tab,
                        onClick = { activeFilter = tab },
                        label = { Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cs.primaryContainer,
                            selectedLabelColor = cs.primary,
                            containerColor = cs.surface,
                            labelColor = cs.onSurfaceVariant
                        )
                    )
                }
            }

            if (activeFilter != AppFilterTab.ALL && hiddenCoreCount > 0) {
                Text(
                    "تم إخفاء $hiddenCoreCount حزمة نظام داخلية ومحمية تلقائياً لتجنب الأعطال.",
                    color = cs.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("ابحث بالاسم أو الحزمة...", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            val filtered = remember(apps, activeFilter, search) {
                apps.filter { app ->
                    val matchesTab = when (activeFilter) {
                        AppFilterTab.BLOATWARE -> app.category == AppCategory.BLOATWARE_SAFE
                        AppFilterTab.USER -> app.category == AppCategory.USER_APP
                        AppFilterTab.OPTIONAL -> app.category == AppCategory.SYSTEM_OPTIONAL
                        AppFilterTab.DISABLED -> !app.isEnabled
                        AppFilterTab.ALL -> true
                    }
                    val matchesSearch = search.isBlank() ||
                        app.label.contains(search, ignoreCase = true) ||
                        app.packageName.contains(search, ignoreCase = true)
                    matchesTab && matchesSearch
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("لا توجد تطبيقات ضمن هذا التصنيف حالياً.", color = cs.onSurfaceVariant, fontSize = 13.sp)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 14.dp)
                ) {
                    items(filtered.take(120), key = { it.packageName }) { app ->
                        AppRowCard(
                            app = app,
                            onStop = { vm.forceStop(app.packageName) },
                            onRestrictBattery = { vm.restrictBattery(app.packageName) },
                            onDisableRequest = { confirmDisable = app },
                            onEnable = { vm.enableApp(app.packageName) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRowCard(
    app: AppEntry,
    onStop: () -> Unit,
    onRestrictBattery: () -> Unit,
    onDisableRequest: () -> Unit,
    onEnable: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = app.packageName) {
        value = withContext(Dispatchers.IO) {
            AppManagerModule.loadAppIconBitmap(ctx, app.packageName, 96)
        }
    }

    val (badgeBg, badgeFg) = when (app.category) {
        AppCategory.BLOATWARE_SAFE -> cs.primaryContainer to cs.primary
        AppCategory.USER_APP -> cs.surfaceVariant to cs.onSurface
        AppCategory.SYSTEM_OPTIONAL -> Color(0xFF3A2D14) to MizanAmber
        AppCategory.SYSTEM_CORE -> cs.surfaceVariant to cs.onSurfaceVariant
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(cs.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = iconBitmap
                    if (bmp != null) {
                        Image(bitmap = bmp, contentDescription = app.label, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(Icons.Default.Android, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(22.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            app.label,
                            color = cs.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                app.category.labelAr,
                                color = badgeFg,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Text(app.noteAr, color = cs.onSurfaceVariant, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(app.packageName, color = cs.onSurfaceVariant.copy(alpha = 0.7f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (!app.isProtected) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onStop,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("إيقاف", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onRestrictBattery,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("تقييد بطارية", fontSize = 10.sp, maxLines = 1, softWrap = false)
                    }
                    if (app.isEnabled) {
                        OutlinedButton(
                            onClick = onDisableRequest,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) {
                            Text("تعطيل", fontSize = 11.sp, color = MizanAmber, maxLines = 1, softWrap = false)
                        }
                    } else {
                        Button(
                            onClick = onEnable,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) {
                            Text("تفعيل", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
