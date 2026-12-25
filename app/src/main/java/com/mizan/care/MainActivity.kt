package com.mizan.care

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.mizan.care.ui.MizanViewModel
import com.mizan.care.ui.theme.MizanAmber
import com.mizan.care.ui.theme.MizanBg
import com.mizan.care.ui.theme.MizanMuted
import com.mizan.care.ui.theme.MizanRed
import com.mizan.care.ui.theme.MizanSurface
import com.mizan.care.ui.theme.MizanSurfaceAlt
import com.mizan.care.ui.theme.MizanTeal
import com.mizan.care.ui.theme.MizanTealSoft
import com.mizan.care.ui.theme.MizanText
import com.mizan.care.ui.theme.MizanTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MizanTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MizanRootScreen()
                }
            }
        }
    }
}

private data class NavTab(val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MizanRootScreen(vm: MizanViewModel = viewModel()) {
    val tabs = listOf(
        NavTab("الرئيسية", Icons.Default.Dashboard),
        NavTab("الشبكة", Icons.Default.NetworkCheck),
        NavTab("التعريب", Icons.Default.Language),
        NavTab("الأوضاع", Icons.Default.Speed),
        NavTab("التطبيقات", Icons.Default.Apps)
    )
    var selectedTab by remember { mutableIntStateOf(0) }
    val busy by vm.busy.collectAsState()
    val banner by vm.statusBanner.collectAsState()
    val privilegeMode by vm.privilegeMode.collectAsState()

    Scaffold(
        containerColor = MizanBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MizanBg),
                title = {
                    Column {
                        Text("ميزان", color = MizanText, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(
                            "صيانة وضبط النظام محلياً",
                            color = MizanMuted,
                            fontSize = 11.sp
                        )
                    }
                },
                actions = {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MizanTeal,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(12.dp))
                    } else {
                        IconButton(onClick = { vm.refreshAll() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث", tint = MizanTeal)
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MizanSurface) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MizanTeal,
                            selectedTextColor = MizanTeal,
                            indicatorColor = MizanTealSoft,
                            unselectedIconColor = MizanMuted,
                            unselectedTextColor = MizanMuted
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
            PrivilegeBanner(privilegeMode, onGrant = { vm.requestShizukuPermission() }, onRefresh = { vm.refreshAll() })

            banner?.let { res ->
                Spacer(Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (res.ok) MizanTealSoft else Color(0xFF3A1E20)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (res.ok) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (res.ok) MizanTeal else MizanRed
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(res.message, color = MizanText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (res.detail.isNotBlank()) {
                                Text(res.detail.take(400), color = MizanMuted, fontSize = 11.sp)
                            }
                        }
                        IconButton(onClick = { vm.clearBanner() }) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = MizanMuted)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    0 -> DashboardTab(vm)
                    1 -> NetworkTab(vm)
                    2 -> LocalizationTab(vm)
                    3 -> PerformanceTab(vm)
                    4 -> AppsAndRollbackTab(vm)
                }
            }
        }
    }
}

@Composable
private fun PrivilegeBanner(
    mode: PrivilegeMode,
    onGrant: () -> Unit,
    onRefresh: () -> Unit
) {
    val (color, title, subtitle) = when (mode) {
        PrivilegeMode.SHIZUKU_READY -> Triple(
            MizanTeal,
            "صلاحية الصيانة العميقة مفعّلة (Shizuku)",
            "التعريب، الشبكة، الكاش، تحسين ART وإدارة التطبيقات جاهزة."
        )
        PrivilegeMode.SHIZUKU_NEEDS_PERMISSION -> Triple(
            MizanAmber,
            "Shizuku يعمل — يحتاج موافقة الصلاحية",
            "اضغط زر «منح الإذن» لتفعيل جميع أدوات الصيانة."
        )
        PrivilegeMode.SHIZUKU_NOT_RUNNING, PrivilegeMode.STANDARD_ONLY -> Triple(
            MizanAmber,
            "وضع الفحص الأساسي فقط",
            "شغّل Shizuku عبر «التصحيح اللاسلكي» من خيارات المطور لفتح الصيانة الكاملة بدون كمبيوتر."
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MizanSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = MizanText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(subtitle, color = MizanMuted, fontSize = 11.sp)
            }
            if (mode == PrivilegeMode.SHIZUKU_NEEDS_PERMISSION) {
                Button(
                    onClick = onGrant,
                    colors = ButtonDefaults.buttonColors(containerColor = MizanTeal)
                ) {
                    Text("منح الإذن", fontSize = 12.sp)
                }
            } else if (mode != PrivilegeMode.SHIZUKU_READY) {
                OutlinedButton(onClick = onRefresh) {
                    Text("فحص", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DashboardTab(vm: MizanViewModel) {
    val diag by vm.diagnostics.collectAsState()
    val scoreColor = when {
        diag.healthScore >= 85 -> MizanTeal
        diag.healthScore >= 65 -> MizanAmber
        else -> MizanRed
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MizanSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("مؤشر صحة الهاتف", color = MizanMuted, fontSize = 12.sp)
                            Text(
                                "${diag.healthScore} / 100",
                                color = scoreColor,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 30.sp
                            )
                            Text("${diag.model} • ${diag.androidVersion}", color = MizanMuted, fontSize = 11.sp)
                        }
                        Button(
                            onClick = { vm.runQuickMaintenance() },
                            colors = ButtonDefaults.buttonColors(containerColor = MizanTeal)
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("صيانة شاملة")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { diag.healthScore / 100f },
                        color = scoreColor,
                        trackColor = MizanSurfaceAlt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    modifier = Modifier.weight(1f),
                    title = "البطارية",
                    value = if (diag.battery.levelPercent >= 0) "${diag.battery.levelPercent}%" else "--",
                    sub = "${diag.battery.temperatureC}°C • ${diag.battery.healthLabel}"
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
                colors = CardDefaults.cardColors(containerColor = MizanSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("نتائج الفحص التلقائي", color = MizanText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    if (diag.issues.isEmpty()) {
                        Text("لا توجد مشاكل حرجة مكتشفة حالياً.", color = MizanTeal, fontSize = 13.sp)
                    } else {
                        diag.issues.forEach { issue ->
                            Text("• $issue", color = MizanAmber, fontSize = 12.sp)
                        }
                    }
                    Text("اللغة الحالية: ${diag.currentLocale}", color = MizanMuted, fontSize = 11.sp)
                    Text("WebView: ${diag.webViewInfo}", color = MizanMuted, fontSize = 11.sp)
                }
            }
        }

        if (diag.recentCrashes.isNotEmpty()) {
            item {
                Text("الانهيارات الحديثة (${diag.recentCrashes.size})", color = MizanText, fontWeight = FontWeight.Bold)
            }
            items(diag.recentCrashes) { crash ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MizanSurface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(crash.packageName, color = MizanText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text(crash.summary, color = MizanRed, fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { vm.forceStop(crash.packageName) }) {
                            Text("إيقاف", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun MetricCard(modifier: Modifier = Modifier, title: String, value: String, sub: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MizanSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, color = MizanMuted, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, color = MizanText, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(sub, color = MizanMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun NetworkTab(vm: MizanViewModel) {
    val ctx = LocalContext.current
    val activeDnsId by vm.activeDnsId.collectAsState()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MizanSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إصلاح الشبكة السريع", color = MizanText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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

        item {
            Text("إعدادات DNS الخاص", color = MizanText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        items(NetworkModule.dnsPresets) { preset ->
            val isSelected = activeDnsId == preset.id
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) MizanTealSoft else MizanSurface
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.applyDns(preset) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preset.label, color = MizanText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(preset.description, color = MizanMuted, fontSize = 11.sp)
                    }
                    if (isSelected) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "مفعّل", tint = MizanTeal, modifier = Modifier.size(20.dp))
                    } else {
                        Text("تطبيق", color = MizanTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            Text("قاعدة بيانات APN الجاهزة (اضغط للنسخ)", color = MizanText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        items(NetworkModule.apnPresets) { apn ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MizanSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { NetworkModule.copyApnToClipboard(ctx, apn) }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("${apn.country} — ${apn.carrier}", color = MizanText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("APN: ${apn.apn}  •  الاسم: ${apn.name}", color = MizanTeal, fontSize = 12.sp)
                    Text(apn.notes, color = MizanMuted, fontSize = 11.sp)
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun LocalizationTab(vm: MizanViewModel) {
    val ctx = LocalContext.current
    val activeLocale by vm.activeLocaleTag.collectAsState()
    var selectedTag by remember(activeLocale) {
        mutableStateOf(activeLocale.ifBlank { "ar-SA" })
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MizanSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("التعريب وتفعيل اللغة العربية", color = MizanText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "إذا كانت العربية محذوفة من قوائم الروم نفسها، استخدم زر «تعريب جميع التطبيقات (Android 13+)» بالأسفل ليفرض العربية على واتساب وتليجرام ويوتيوب وتطبيقات جوجل مباشرة حتى بدون دعم الروم.",
                        color = MizanMuted,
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
                        colors = ButtonDefaults.buttonColors(containerColor = MizanTeal),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "تعريب جميع التطبيقات ($selectedTag) — Android 13+",
                            color = Color(0xFF042220),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        items(LocalizationModule.presets) { preset ->
            val isSelected = activeLocale.equals(preset.tag, ignoreCase = true) ||
                (activeLocale.isBlank() && selectedTag == preset.tag)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) MizanTealSoft else MizanSurface
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        selectedTag = preset.tag
                        vm.applyLocale(preset.tag)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preset.label, color = MizanText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("${preset.tag} • ${preset.description}", color = MizanMuted, fontSize = 11.sp)
                    }
                    if (isSelected) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "مفعّل", tint = MizanTeal, modifier = Modifier.size(20.dp))
                    } else {
                        Text("تفعيل", color = MizanTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun PerformanceTab(vm: MizanViewModel) {
    val activeAnim by vm.activeAnimScale.collectAsState()
    val activeModeId by vm.activeModeId.collectAsState()
    var showModes by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { showModes = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (showModes) MizanTeal else MizanSurfaceAlt,
                    contentColor = if (showModes) Color(0xFF042220) else MizanText
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("أوضاع الاستخدام (${ModesModule.presets.size})", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            Button(
                onClick = { showModes = false },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!showModes) MizanTeal else MizanSurfaceAlt,
                    contentColor = if (!showModes) Color(0xFF042220) else MizanText
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("أدوات الصيانة", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }

        if (showModes) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(ModesModule.presets, key = { it.id }) { mode ->
                    val isSelected = activeModeId == mode.id
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MizanTealSoft else MizanSurface
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.activateMode(mode) }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(mode.title, color = MizanText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                if (isSelected) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = "مفعّل",
                                            tint = MizanTeal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text("مفعّل", color = MizanTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Text("تفعيل", color = MizanTeal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(mode.summary, color = MizanMuted, fontSize = 12.sp)
                            mode.actions.forEach { act ->
                                Text("• $act", color = if (isSelected) MizanText else MizanMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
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
                        description = "يعيد تجميع وتنظيم التطبيقات (bg-dexopt-job) لتقليل التهنيج واستهلاك البطارية بعد التحديثات.",
                        buttonText = "تشغيل التحسين",
                        onClick = { vm.runArtOpt() }
                    )
                }
                item {
                    ActionCard(
                        title = "إيقاف العمليات العالقة",
                        description = "ينهي العمليات المؤقتة في الخلفية (am kill-all) لتفريغ الذاكرة العشوائية.",
                        buttonText = "تنظيف الرام",
                        onClick = { vm.killBg() }
                    )
                }
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MizanSurface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("سرعة الرسوميات والأنيميشن", color = MizanText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("0.5" to "سريع 0.5x", "1.0" to "طبيعي 1.0x", "0.0" to "فوري 0x").forEach { (value, label) ->
                                    val selected = activeAnim == value
                                    Button(
                                        onClick = { vm.setAnimationScale(value) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (selected) MizanTeal else MizanSurfaceAlt,
                                            contentColor = if (selected) Color(0xFF042220) else MizanText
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

@Composable
private fun ActionCard(title: String, description: String, buttonText: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MizanSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = MizanText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(description, color = MizanMuted, fontSize = 12.sp)
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = MizanTeal)
            ) {
                Text(buttonText)
            }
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
            containerColor = MizanSurface,
            title = {
                Text("تأكيد تعطيل ${target.label}", color = MizanText, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(target.noteAr, color = MizanTeal, fontSize = 13.sp)
                    Text(
                        "سيتم تعطيل التطبيق للمستخدم الحالي فقط بدون حذف بياناته، ويمكنك استرجاعه بضغطة واحدة من خانة «التراجع».",
                        color = MizanMuted,
                        fontSize = 12.sp
                    )
                    Text(target.packageName, color = MizanMuted, fontSize = 10.sp)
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
                    Text("إلغاء", color = MizanMuted, maxLines = 1)
                }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { showRollback = false },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!showRollback) MizanTeal else MizanSurfaceAlt,
                    contentColor = if (!showRollback) Color(0xFF042220) else MizanText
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
                    containerColor = if (showRollback) MizanTeal else MizanSurfaceAlt,
                    contentColor = if (showRollback) Color(0xFF042220) else MizanText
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
            if (rollbacks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("لا توجد تغييرات مسجّلة للتراجع عنها حالياً.", color = MizanMuted)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(rollbacks, key = { it.id }) { entry ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MizanSurface),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, color = MizanText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    Text(entry.category, color = MizanMuted, fontSize = 11.sp)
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
                            selectedContainerColor = MizanTealSoft,
                            selectedLabelColor = MizanTeal,
                            containerColor = MizanSurface,
                            labelColor = MizanMuted
                        )
                    )
                }
            }

            if (activeFilter != AppFilterTab.ALL && hiddenCoreCount > 0) {
                Text(
                    "تم إخفاء $hiddenCoreCount حزمة نظام داخلية ومحمية تلقائياً لتجنب الارتباك والأعطال.",
                    color = MizanMuted,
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
                    Text("لا توجد تطبيقات ضمن هذا التصنيف حالياً.", color = MizanMuted, fontSize = 13.sp)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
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
    val ctx = LocalContext.current
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = app.packageName) {
        value = withContext(Dispatchers.IO) {
            AppManagerModule.loadAppIconBitmap(ctx, app.packageName, 96)
        }
    }

    val (badgeBg, badgeFg) = when (app.category) {
        AppCategory.BLOATWARE_SAFE -> MizanTealSoft to MizanTeal
        AppCategory.USER_APP -> Color(0xFF1A2A3F) to Color(0xFF8EC5FF)
        AppCategory.SYSTEM_OPTIONAL -> Color(0xFF3A2D14) to MizanAmber
        AppCategory.SYSTEM_CORE -> MizanSurfaceAlt to MizanMuted
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MizanSurface),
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
                        .background(MizanSurfaceAlt),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = iconBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = app.label,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            Icons.Default.Android,
                            contentDescription = null,
                            tint = MizanMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            app.label,
                            color = MizanText,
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
                    Text(
                        app.noteAr,
                        color = MizanMuted,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        app.packageName,
                        color = MizanMuted.copy(alpha = 0.65f),
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!app.isProtected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onStop,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    ) {
                        Text("إيقاف", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onRestrictBattery,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    ) {
                        Text("تقييد بطارية", fontSize = 10.sp, maxLines = 1, softWrap = false)
                    }
                    if (app.isEnabled) {
                        OutlinedButton(
                            onClick = onDisableRequest,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                        ) {
                            Text("تعطيل", fontSize = 11.sp, color = MizanAmber, maxLines = 1, softWrap = false)
                        }
                    } else {
                        Button(
                            onClick = onEnable,
                            colors = ButtonDefaults.buttonColors(containerColor = MizanTeal),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                        ) {
                            Text("تفعيل", fontSize = 11.sp, color = Color(0xFF042220), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
