package com.batterydoctor.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.batterydoctor.app.data.*

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); if (android.os.Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS); setContent { BatteryDoctorTheme { App() } } }
}

private val Navy = Color(0xFF090B12); private val Card = Color(0xFF141824); private val Mint = Color(0xFF66E3B4); private val Muted = Color(0xFF98A0B2)
@Composable fun BatteryDoctorTheme(content: @Composable () -> Unit) { MaterialTheme(colorScheme = darkColorScheme(background = Navy, surface = Card, primary = Mint, onPrimary = Color.Black, onBackground = Color.White, onSurface = Color.White, secondary = Color(0xFF8BA7FF)), content = content) }

private enum class Page(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) { HOME("Home", Icons.Default.Home), HEALTH("Battery Health", Icons.Default.BatteryFull), DRAIN("Drain Analyzer", Icons.Default.Timeline), OPTIMIZE("Optimization", Icons.Default.AutoFixHigh), DEVICE("Device Info", Icons.Default.PhoneAndroid), SETTINGS("Settings", Icons.Default.Settings) }

@Composable private fun App(vm: DiagnosticsViewModel = viewModel()) {
    var page by remember { mutableStateOf(Page.HOME) }; val state by vm.state.collectAsState()
    Scaffold(containerColor = Navy, bottomBar = { NavigationBar(containerColor = Card) { Page.entries.forEach { p -> NavigationBarItem(selected = page == p, onClick = { page = p }, icon = { Icon(p.icon, null) }, label = { Text(p.title.substringBefore(' '), maxLines = 1) }) } } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) { Header(page.title, vm::refresh); Box(Modifier.weight(1f)) { when (page) { Page.HOME -> Home(state, onMore = { page = Page.HEALTH }); Page.HEALTH -> Health(state); Page.DRAIN -> Drain(state); Page.OPTIMIZE -> Optimize(); Page.DEVICE -> Device(state); Page.SETTINGS -> Settings() } } }
    }
}

@Composable private fun Header(title: String, refresh: () -> Unit) { Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Column { Text("BATTERY DOCTOR", color = Mint, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold); Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }; IconButton(refresh) { Icon(Icons.Default.Refresh, "Refresh") } } }
@Composable private fun Scroll(content: @Composable ColumnScope.() -> Unit) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = { item { Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content) } }) }
@Composable private fun Home(s: DiagnosticState, onMore: () -> Unit) { Scroll { BatteryHero(s.battery); Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Metric("Temperature", s.battery.temperatureC?.let { "%.1f°C".format(it) } ?: "Unavailable", Icons.Default.Thermostat, Modifier.weight(1f)); Metric("Voltage", s.battery.voltageV?.let { "%.2f V".format(it) } ?: "Unavailable", Icons.Default.Bolt, Modifier.weight(1f)) }; Section("Today") { Text("Battery level history", color = Muted); MiniChart(s.history); Text(if (s.history.size > 1) "${s.history.last()}% current • ${s.history.first()}% oldest sample" else "Collecting samples in the background", color = Muted, style = MaterialTheme.typography.bodySmall) }; Button(onMore, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("View battery health") } } }
@Composable private fun BatteryHero(b: BatterySnapshot) { Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Card), shape = RoundedCornerShape(24.dp)) { Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) { ProgressRing(b.level); Spacer(Modifier.width(20.dp)); Column { Text("Battery status", color = Muted); Text(b.status, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text(b.source, color = Mint); Text("${b.technology} chemistry", color = Muted, style = MaterialTheme.typography.bodySmall) } } } }
@Composable private fun ProgressRing(level: Int) { val progress by animateFloatAsState(level / 100f, label = "battery"); Box(Modifier.size(116.dp), Alignment.Center) { Canvas(Modifier.fillMaxSize()) { drawArc(Color(0xFF252B3A), -90f, 360f, false, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round)); drawArc(Mint, -90f, 360f * progress, false, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round)) }; Text("$level%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) } }
@Composable private fun Health(s: DiagnosticState) { Scroll { BatteryHero(s.battery); Section("Health estimate") { InfoRow("Estimated health", s.battery.capacityMah?.let { "Hardware reading" } ?: "Unavailable on this device", "Android does not expose a universal health percentage."); InfoRow("Charge counter", s.battery.chargeCounterMah?.let { "$it mAh" } ?: "Unavailable", "Reported by BatteryManager when supported"); InfoRow("Wear", "Not calculated", "Requires a reliable design-capacity baseline"); InfoRow("Cycle count", "Unavailable", "Not part of the public Android API on most devices") }; Notice("Accurate note", "Software cannot chemically restore lost lithium-ion capacity. Calibration may improve percentage readings, but it cannot reverse battery aging.") } }
@Composable private fun Drain(s: DiagnosticState) { Scroll { Section("Drain analyzer") { Text("Local battery samples", color = Muted); MiniChart(s.history); InfoRow("Average drain", "Collecting data", "At least two time-separated samples are needed"); InfoRow("Screen-on drain", "Unavailable", "Android restricts per-app and screen attribution without privileged access"); InfoRow("High-drain apps", "Unavailable", "System battery statistics are protected on many devices") }; Notice("Privacy", "Samples stay on this device. Battery Doctor does not need your app usage, contacts, or location data.") } }
@Composable private fun Optimize() { Scroll { Text("Recommendations", color = Muted); Recommendation("Battery Saver", "Turn it on during travel or when you need extra runway.", Icons.Default.BatterySaver); Recommendation("Screen brightness", "Adaptive brightness and a shorter timeout are usually the biggest safe wins.", Icons.Default.Brightness6); Recommendation("Background activity", "Review heavy apps in Android Settings > Battery. Battery Doctor cannot silently restrict them.", Icons.Default.Apps); Recommendation("Charging temperature", "Remove heat sources and avoid charging under pillows or in direct sun.", Icons.Default.Thermostat); Recommendation("80% habit", "An 80% target can reduce time at high voltage, but Battery Doctor cannot control charging limits.", Icons.Default.Favorite) } }
@Composable private fun Device(s: DiagnosticState) { val d = s.device; Scroll { Section("Device") { InfoRow("Brand / model", "${d.brand} ${d.model}", d.manufacturer); InfoRow("Android", d.android, "SDK ${d.sdk}"); InfoRow("CPU", d.cpu, "Public architecture information"); InfoRow("RAM", "${d.ramAvailable} free", "${d.ramTotal} total"); InfoRow("Storage", "${d.storageFree} free", "${d.storageUsed} used / ${d.storageTotal} total"); InfoRow("Display", d.resolution, d.refreshRate); InfoRow("Uptime", d.uptime, "Since last reboot"); InfoRow("Network", d.network, "Active network status") } } }
@Composable private fun Settings() { Scroll { Section("Settings") { InfoRow("Charging alerts", "Notifications enabled", "Permission is requested on first launch"); InfoRow("Sampling", "On app refresh", "Android background limits are respected"); InfoRow("Data", "On-device only", "No account or cloud sync") }; Notice("About unavailable data", "Design capacity, cycle count, per-app drain, and charge-limit control depend on OEM hardware or privileged system APIs and may not be available to regular apps.") } }

@Composable private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); Card(colors = CardDefaults.cardColors(containerColor = Card), shape = RoundedCornerShape(20.dp)) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content) } } }
@Composable private fun Metric(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) { Card(modifier, colors = CardDefaults.cardColors(containerColor = Card), shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(16.dp)) { Icon(icon, null, tint = Mint); Spacer(Modifier.height(10.dp)); Text(title, color = Muted, style = MaterialTheme.typography.labelMedium); Text(value, fontWeight = FontWeight.Bold) } } }
@Composable private fun InfoRow(label: String, value: String, detail: String) { Column { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(label, color = Muted); Text(value, fontWeight = FontWeight.SemiBold) }; Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall) } }
@Composable private fun Notice(title: String, body: String) { Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF182B29)), shape = RoundedCornerShape(18.dp)) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) { Icon(Icons.Default.Info, null, tint = Mint); Spacer(Modifier.width(12.dp)); Column { Text(title, fontWeight = FontWeight.Bold); Text(body, color = Muted, style = MaterialTheme.typography.bodySmall) } } } }
@Composable private fun Recommendation(title: String, body: String, icon: androidx.compose.ui.graphics.vector.ImageVector) { Card(colors = CardDefaults.cardColors(containerColor = Card), shape = RoundedCornerShape(18.dp)) { Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF203632)), Alignment.Center) { Icon(icon, null, tint = Mint) }; Spacer(Modifier.width(14.dp)); Column { Text(title, fontWeight = FontWeight.Bold); Text(body, color = Muted, style = MaterialTheme.typography.bodySmall) } } } }
@Composable private fun MiniChart(values: List<Int>) { Canvas(Modifier.fillMaxWidth().height(100.dp)) { if (values.size > 1) { val min = values.min().toFloat(); val max = values.max().toFloat().coerceAtLeast(min + 1); val path = Path(); values.forEachIndexed { i, value -> val x = i * size.width / (values.size - 1); val y = size.height - ((value - min) / (max - min) * size.height); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }; drawPath(path, Mint, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } else drawLine(Muted, Offset(0f, 50f), Offset(size.width, 50f), 2.dp.toPx()) } }
