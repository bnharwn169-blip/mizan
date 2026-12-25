package com.mizan.care

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mizan.care.core.PrivilegeMode
import com.mizan.care.modules.LocalizationModule
import com.mizan.care.modules.NetworkModule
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
        NavTab("الأداء", Icons.Default.Speed),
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
                        label = { Text(tab.label, fontSize = 11.sp) }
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
                            Text("إنعاش الشريحة", fontSize = 12.sp)
                        }
                        Button(onClick = { vm.restartWifi() }, modifier = Modifier.weight(1f)) {
                            Text("إعادة الواي فاي", fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.testNetwork() }, modifier = Modifier.weight(1f)) {
                            Text("فحص Ping", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { vm.openRadioInfo(ctx) }, modifier = Modifier.weight(1f)) {
                            Text("4G / 5G المخفية", fontSize = 12.sp)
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
            Card(
                colors = CardDefaults.cardColors(containerColor = MizanSurface),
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
                    Text("تطبيق", color = MizanTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
                        "يمكّن هذا القسم صلاحية CHANGE_CONFIGURATION لتفعيل العربية في الهواتف الأمريكية أو الكورية التي تخفيها. إذا كانت حزمة اللغة محذوفة كلياً من الروم، فستتعرب التطبيقات المدعومة فقط.",
                        color = MizanMuted,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.grantLocalePermission() }, modifier = Modifier.weight(1f)) {
                            Text("منح الصلاحية", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { vm.openLanguageSettings(ctx) }, modifier = Modifier.weight(1f)) {
                            Text("إعدادات اللغة", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        items(LocalizationModule.presets) { preset ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MizanSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.applyLocale(preset.tag) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preset.label, color = MizanText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("${preset.tag} • ${preset.description}", color = MizanMuted, fontSize = 11.sp)
                    }
                    Text("تفعيل", color = MizanTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun PerformanceTab(vm: MizanViewModel) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        Button(onClick = { vm.setAnimationScale("0.5") }, modifier = Modifier.weight(1f)) {
                            Text("سريع 0.5x")
                        }
                        OutlinedButton(onClick = { vm.setAnimationScale("1.0") }, modifier = Modifier.weight(1f)) {
                            Text("طبيعي 1.0x")
                        }
                        OutlinedButton(onClick = { vm.setAnimationScale("0.0") }, modifier = Modifier.weight(1f)) {
                            Text("فوري 0x")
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
        item { Spacer(Modifier.height(12.dp)) }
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

@Composable
private fun AppsAndRollbackTab(vm: MizanViewModel) {
    val apps by vm.apps.collectAsState()
    val rollbacks by vm.rollbacks.collectAsState()
    var showRollback by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { showRollback = false },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!showRollback) MizanTeal else MizanSurfaceAlt
                ),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("التطبيقات (${apps.size})")
            }
            Button(
                onClick = { showRollback = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (showRollback) MizanTeal else MizanSurfaceAlt
                ),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("التراجع (${rollbacks.size})")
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
                                Button(onClick = { vm.undoEntry(entry) }) {
                                    Text("تراجع", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("ابحث عن اسم أو حزمة تطبيق...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            val filtered = apps.filter {
                search.isBlank() ||
                    it.label.contains(search, ignoreCase = true) ||
                    it.packageName.contains(search, ignoreCase = true)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered.take(100), key = { it.packageName }) { app ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MizanSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.label, color = MizanText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(app.packageName, color = MizanMuted, fontSize = 10.sp)
                                }
                                if (app.isProtected) {
                                    Text("محمي", color = MizanTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (!app.isProtected) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { vm.forceStop(app.packageName) }) {
                                        Text("إيقاف", fontSize = 11.sp)
                                    }
                                    OutlinedButton(onClick = { vm.restrictBattery(app.packageName) }) {
                                        Text("تقييد بطارية", fontSize = 11.sp)
                                    }
                                    if (app.isEnabled) {
                                        OutlinedButton(onClick = { vm.disableApp(app) }) {
                                            Text("تعطيل", fontSize = 11.sp, color = MizanAmber)
                                        }
                                    } else {
                                        Button(onClick = { vm.enableApp(app.packageName) }) {
                                            Text("تفعيل", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
