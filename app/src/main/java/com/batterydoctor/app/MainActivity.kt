package com.batterydoctor.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.batterydoctor.app.data.BatterySnapshot
import com.batterydoctor.app.data.CapacityAnalysis
import com.batterydoctor.app.data.DiagnosticState
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent { BatteryDoctorTheme { App() } }
    }
}

private val Navy = Color(0xFF090B12)
private val Card = Color(0xFF141824)
private val Mint = Color(0xFF66E3B4)
private val Muted = Color(0xFF98A0B2)

@Composable fun BatteryDoctorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(background = Navy, surface = Card, primary = Mint, onPrimary = Color.Black, onBackground = Color.White, onSurface = Color.White, secondary = Color(0xFF8BA7FF)), content = content)
}

private enum class Page(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home), BATTERY("Battery", Icons.Default.BatteryFull), DRAIN("Drain", Icons.Default.Timeline),
    OPTIMIZE("Optimize", Icons.Default.AutoFixHigh), DEVICE("Device", Icons.Default.PhoneAndroid), SETTINGS("Settings", Icons.Default.Settings)
}

@Composable private fun App(vm: DiagnosticsViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by vm.state.collectAsState()
    var pageKey by rememberSaveable { mutableStateOf(Page.HOME.name) }
    val page = Page.valueOf(pageKey)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) vm.refresh() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    if (state.isLoading) {
        BrandInitialization()
        return
    }
    Scaffold(containerColor = Navy, bottomBar = {
        NavigationBar(containerColor = Card) {
            Page.entries.forEach { destination -> NavigationBarItem(selected = page == destination, onClick = { pageKey = destination.name }, icon = { Icon(destination.icon, destination.title) }, label = { Text(destination.title, maxLines = 1) }) }
        }
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Header(page.title, vm::refresh)
            state.errorMessage?.let { ErrorBanner(it, vm::refresh) }
            Box(Modifier.weight(1f)) {
                when (page) {
                    Page.HOME -> Home(state) { pageKey = Page.BATTERY.name }
                    Page.BATTERY -> Battery(state, vm::saveDesignCapacityMah)
                    Page.DRAIN -> Drain(state, context)
                    Page.OPTIMIZE -> Optimize(context)
                    Page.DEVICE -> Device(state)
                    Page.SETTINGS -> AppSettings(context, state.history.isNotEmpty(), vm::clearHistory)
                }
            }
        }
    }
}

@Composable private fun BrandInitialization() {
    val transition = rememberInfiniteTransition(label = "brand-energy")
    val glow by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100)),
        label = "brand-glow"
    )
    Box(Modifier.fillMaxSize().background(Navy), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))
            Icon(
                painter = painterResource(com.batterydoctor.app.R.drawable.ic_battery_doctor_foreground),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(132.dp).alpha(glow)
            )
            Spacer(Modifier.height(22.dp))
            Text("BATTERY DOCTOR", color = Mint, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Battery health, made clearer", color = Color.White, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.weight(1f))
            Text("Designed by Zkofficial", color = Muted, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable private fun Header(title: String, refresh: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column { Text("BATTERY DOCTOR", color = Mint, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold); Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        IconButton(onClick = refresh) { Icon(Icons.Default.Refresh, "Refresh battery and device data") }
    }
}

@Composable private fun ErrorBanner(message: String, retry: () -> Unit) {
    Card(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF3A2225)), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Warning, null, tint = Color(0xFFFFB4AB)); Spacer(Modifier.width(8.dp)); Text(message, Modifier.weight(1f), color = Color(0xFFFFDAD6), style = MaterialTheme.typography.bodySmall); TextButton(onClick = retry) { Text("Retry") } }
    }
}

@Composable private fun Scroll(content: @Composable ColumnScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { item { Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content) } }
}

@Composable private fun Home(state: DiagnosticState, onBattery: () -> Unit) {
    Scroll {
        BatteryHero(state.battery); HealthCard(state.battery, state.capacity, onBattery)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Metric("Temperature", state.battery.temperatureC?.let { "%.1f°C".format(it) } ?: "Unavailable", Icons.Default.Thermostat, Modifier.weight(1f)); Metric("Voltage", state.battery.voltageV?.let { "%.2f V".format(it) } ?: "Unavailable", Icons.Default.Bolt, Modifier.weight(1f)) }
        Section("Live reading") { InfoRow("Level", "${state.battery.level}%", "Updates from Android battery broadcasts"); InfoRow("Charging", state.battery.status, state.battery.source); InfoRow("Current", state.battery.currentMa?.let { "$it mA" } ?: "Unavailable", "Only shown when the device exposes it") }
        Section("Today") { Text("Battery level history", color = Muted); MiniChart(state.history.map { it.level }); Text(if (state.history.size > 1) "${state.history.last().level}% current • ${state.history.first().level}% oldest sample" else "Collecting samples as battery updates arrive", color = Muted, style = MaterialTheme.typography.bodySmall) }
        OutlinedButton(onClick = onBattery, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Open Battery details") }
    }
}

@Composable private fun Battery(state: DiagnosticState, saveDesignCapacity: (Double?) -> Unit) {
    var showDesignCapacityDialog by rememberSaveable { mutableStateOf(false) }
    var designCapacityText by rememberSaveable { mutableStateOf("") }
    Scroll {
        BatteryHero(state.battery); HealthCard(state.battery, state.capacity)
        CapacityDashboard(state.capacity) {
            designCapacityText = state.capacity.userDesignCapacityMah?.toString() ?: ""
            showDesignCapacityDialog = true
        }
        Section("Battery readings") {
            InfoRow("Temperature", state.battery.temperatureC?.let { "%.1f°C".format(it) } ?: "Unavailable", "BatteryManager.EXTRA_TEMPERATURE")
            InfoRow("Voltage", state.battery.voltageV?.let { "%.2f V".format(it) } ?: "Unavailable", "BatteryManager.EXTRA_VOLTAGE")
            InfoRow("Charging current", state.battery.currentMa?.let { "$it mA" } ?: "Unavailable", "Reported by the device when supported")
            InfoRow("Average current", state.battery.currentAverageMa?.let { "$it mA" } ?: "Unavailable", "BatteryManager average current property when supported")
            InfoRow("Power source", state.battery.source, state.battery.status); InfoRow("Technology", state.battery.technology, "Reported by Android")
            InfoRow("Device condition", state.battery.deviceHealth, "BatteryManager.EXTRA_HEALTH")
            InfoRow("Charge counter", state.battery.chargeCounterMah?.let(::formatMah) ?: "Unavailable", "Remaining charge reported by BatteryManager; not design capacity")
        }
        Notice("Recovery guidance", "Calibration may improve percentage reporting, but no app can chemically restore capacity lost by lithium-ion aging.")
    }
    if (showDesignCapacityDialog) {
        AlertDialog(
            onDismissRequest = { showDesignCapacityDialog = false },
            title = { Text("Optional design capacity") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter the manufacturer's rated capacity from the device box or service documentation. This value is user-provided and makes health an estimate.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = designCapacityText, onValueChange = { designCapacityText = it.filter { char -> char.isDigit() || char == '.' } }, label = { Text("Capacity in mAh") }, singleLine = true)
                }
            },
            dismissButton = { TextButton(onClick = { saveDesignCapacity(null); showDesignCapacityDialog = false }) { Text("Clear") } },
            confirmButton = { TextButton(onClick = { saveDesignCapacity(designCapacityText.toDoubleOrNull()?.takeIf { it > 0.0 }); showDesignCapacityDialog = false }) { Text("Save") } }
        )
    }
}

@Composable private fun BatteryHero(battery: BatterySnapshot) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Card), shape = RoundedCornerShape(24.dp)) {
        Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) { ProgressRing(battery.level); Spacer(Modifier.width(20.dp)); Column { Text("Battery level", color = Muted); Text("${battery.level}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text(battery.status, color = Mint); Text(battery.source, color = Muted, style = MaterialTheme.typography.bodySmall) } }
    }
}

@Composable private fun HealthCard(battery: BatterySnapshot, capacity: CapacityAnalysis, onClick: (() -> Unit)? = null) {
    val modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF182B29)), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.HealthAndSafety, null, tint = Mint, modifier = Modifier.size(30.dp)); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text("Battery health", fontWeight = FontWeight.Bold); Text(capacity.healthPercent?.let { "$it%${if (capacity.isPreliminary) " (preliminary estimate)" else " (estimated)"}" } ?: "Battery health percentage unavailable on this device.", color = if (capacity.healthPercent == null) Muted else Mint); Text(capacity.estimatedUsableCapacityMah?.let { "Usable capacity estimate: ${formatMah(it)}" } ?: "Collecting charge-counter measurements", color = Muted, style = MaterialTheme.typography.bodySmall) }
            if (onClick != null) Icon(Icons.Default.ChevronRight, "Open battery details", tint = Muted)
        }
    }
}

@Composable private fun CapacityDashboard(capacity: CapacityAnalysis, onDesignCapacity: () -> Unit) {
    Section("Capacity & health analysis") {
        InfoRow("Health", capacity.healthPercent?.let { "$it% (estimated)" } ?: "Unavailable", if (capacity.healthPercent == null) "Needs a reliable capacity estimate and a design capacity" else "Calculated from estimated full-charge capacity and user-provided design capacity")
        InfoRow("Usable capacity", capacity.estimatedUsableCapacityMah?.let(::formatMah) ?: "Collecting data", "Estimated from charge-counter change over a real level change")
        InfoRow("Full-charge estimate", capacity.estimatedFullChargeCapacityMah?.let(::formatMah) ?: "Unavailable", "Extrapolated only from charge-counter readings near 95–100%; not a manufacturer value")
        InfoRow("Design capacity", capacity.designCapacityMah?.let(::formatMah) ?: "Unavailable", capacity.designCapacitySource)
        InfoRow("Remaining usable charge", capacity.remainingCapacityMah?.let(::formatMah) ?: "Unavailable", "Current BatteryManager charge counter")
        Text("Measurement confidence", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Mint, trackColor = Color(0xFF303633))
        Text("Evidence collection has no arbitrary percentage; confidence changes only when valid measurements support it.", color = Muted, style = MaterialTheme.typography.bodySmall)
        InfoRow("Valid segments", capacity.validMeasurementCount.toString(), "Rejected duplicates, incomplete readings and sudden jumps are not counted")
        InfoRow("Observation time", formatObservation(capacity.observationMinutes), "${formatObservation(capacity.minimumObservationMinutes)} minimum preliminary target; ${formatObservation(capacity.targetObservationMinutes)} maximum target")
        InfoRow("Charging sessions", capacity.chargingSessionCount.toString(), "Separate valid charging periods")
        InfoRow("Discharging sessions", capacity.dischargingSessionCount.toString(), "Separate valid discharging periods")
        InfoRow("Confidence", capacity.confidence, "Charge-counter reliability: ${capacity.counterReliability}")
        Text(capacity.confidenceMessage, color = Mint, style = MaterialTheme.typography.bodySmall)
        Text(capacity.confidenceRequirements, color = Muted, style = MaterialTheme.typography.bodySmall)
        if (capacity.observationMinutes >= capacity.targetObservationMinutes && capacity.confidence == "Low") {
            Text("The 18-hour target was reached, but the required evidence is still missing. Continue normal usage; no health value is fabricated.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        capacity.healthPercent?.let { InfoRow("Degradation", "${capacity.degradationPercent}% estimated", "Relative to the user-provided design capacity") }
        if (capacity.capacityTrend.size > 1) {
            Text("Capacity trend", color = Muted)
            CapacityChart(capacity.capacityTrend.map { it.estimatedCapacityMah })
        } else {
            Text("Keep using the phone normally while Battery Doctor observes charging and discharging. No artificial discharge test is performed.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        capacity.chargingSegments.lastOrNull()?.let { segment ->
            InfoRow("Latest charging segment", "${segment.startLevel}% → ${segment.endLevel}%", "${segment.durationMinutes} min • ${formatMah(segment.energyMah)} • ${segment.rateMahPerHour.roundToInt()} mAh/hour estimated")
        }
        capacity.dischargingSegments.lastOrNull()?.let { segment ->
            InfoRow("Latest discharge segment", "${segment.startLevel}% → ${segment.endLevel}%", "${segment.durationMinutes} min • ${formatMah(segment.energyMah)} • ${segment.rateMahPerHour.roundToInt()} mAh/hour estimated")
        }
        OutlinedButton(onClick = onDesignCapacity, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(if (capacity.userDesignCapacityMah == null) "Add optional design capacity" else "Edit design capacity") }
        Text("Battery percentage is rounded by Android and hardware reporting varies. These are estimates, not laboratory measurements.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun ProgressRing(level: Int) {
    val progress by animateFloatAsState(level / 100f, label = "battery")
    Box(Modifier.size(116.dp), Alignment.Center) { Canvas(Modifier.fillMaxSize()) { drawArc(Color(0xFF252B3A), -90f, 360f, false, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round)); drawArc(Mint, -90f, 360f * progress, false, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round)) }; Text("$level%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
}

@Composable private fun Drain(state: DiagnosticState, context: Context) {
    Scroll {
        Section("Drain analyzer") {
            Text("Local battery samples", color = Muted)
            MiniChart(state.history.map { it.level })
            InfoRow("Screen-on time", if (state.screenOnMinutes > 0) "${state.screenOnMinutes} min" else "Collecting data", "Tracked from screen state broadcasts")
            InfoRow("Screen-on drain", state.screenOnDrainPerHour?.let { "%.1f%%/hour (estimated)".format(it) } ?: "Estimate unavailable", "Requires at least 10 minutes of valid screen-on samples")
        }
        Section("Most-used apps (usage-based estimate)") {
            if (!state.usageAccessGranted) {
                Text("Usage Access is optional. Foreground time is not actual battery consumption.", color = Muted, style = MaterialTheme.typography.bodySmall)
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Grant Usage Access") }
            } else if (state.mostUsedApps.isEmpty()) {
                Text("No foreground usage data is available for the last 24 hours.", color = Muted)
            } else {
                state.mostUsedApps.forEach { app -> InfoRow(app.label, "${app.foregroundMinutes} min", app.packageName) }
                Text("Foreground time only; this does not measure actual battery consumption.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Notice("Privacy", "Usage Access is never collected or transmitted. Data is queried locally only after you grant Android's permission.")
    }
}

private enum class OptimizationAction { BATTERY_SAVER, DISPLAY, BATTERY_USAGE, TEMPERATURE, CHARGING_HABIT }

@Composable private fun Optimize(context: Context) {
    var dialogAction by remember { mutableStateOf<OptimizationAction?>(null) }
    Scroll {
        Text("Recommendations", color = Muted)
        Recommendation("Battery Saver", "Open Android's Battery Saver settings and choose when to enable it.", Icons.Default.BatterySaver) { if (!openSettings(context, Settings.ACTION_BATTERY_SAVER_SETTINGS)) dialogAction = OptimizationAction.BATTERY_SAVER }
        Recommendation("Screen brightness", "Open display settings to review adaptive brightness and screen timeout.", Icons.Default.Brightness6) { if (!openSettings(context, Settings.ACTION_DISPLAY_SETTINGS)) dialogAction = OptimizationAction.DISPLAY }
        Recommendation("Background activity", "Open Android app controls to review background activity and battery use.", Icons.Default.Apps) { if (!openAppDetails(context)) dialogAction = OptimizationAction.BATTERY_USAGE }
        Recommendation("Charging temperature", "Learn practical steps to keep a charging phone cool.", Icons.Default.Thermostat) { dialogAction = OptimizationAction.TEMPERATURE }
        Recommendation("80% charging habit", "Learn why spending less time at a full charge may reduce stress on the battery.", Icons.Default.Favorite) { dialogAction = OptimizationAction.CHARGING_HABIT }
    }
    dialogAction?.let { action ->
        val title = when (action) { OptimizationAction.BATTERY_SAVER -> "Battery Saver settings unavailable"; OptimizationAction.DISPLAY -> "Display settings unavailable"; OptimizationAction.BATTERY_USAGE -> "Battery usage settings unavailable"; OptimizationAction.TEMPERATURE -> "Protect charging temperature"; OptimizationAction.CHARGING_HABIT -> "About an 80% habit" }
        val body = when (action) { OptimizationAction.BATTERY_SAVER -> "Open Android Settings and search for Battery Saver. Battery Doctor cannot silently change this protected setting."; OptimizationAction.DISPLAY -> "Open Android Settings and search for Display to adjust brightness and timeout."; OptimizationAction.BATTERY_USAGE -> "Open Android Settings and search for Battery to review background activity."; OptimizationAction.TEMPERATURE -> "Remove heat sources, avoid direct sun, keep vents clear, and do not charge under bedding. If the phone becomes unusually hot, unplug it and let it cool."; OptimizationAction.CHARGING_HABIT -> "An 80% target can reduce time spent at high voltage on some devices. Battery Doctor cannot enforce a charging limit unless the device provides its own control." }
        AlertDialog(onDismissRequest = { dialogAction = null }, title = { Text(title) }, text = { Text(body) }, confirmButton = { TextButton(onClick = { dialogAction = null }) { Text("Done") } })
    }
}

private fun openSettings(context: Context, vararg actions: String): Boolean {
    for (action in actions) { val intent = Intent(action); if (intent.resolveActivity(context.packageManager) != null) { context.startActivity(intent); return true } }
    return false
}

private fun openAppDetails(context: Context): Boolean {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.parse("package:${context.packageName}") }
    if (intent.resolveActivity(context.packageManager) == null) return false
    context.startActivity(intent)
    return true
}

@Composable private fun Device(state: DiagnosticState) {
    val device = state.device
    Scroll { Section("Device") { InfoRow("Brand / model", "${device.brand} ${device.model}", device.manufacturer); InfoRow("Android", device.android, "SDK ${device.sdk}"); InfoRow("CPU", device.cpu, "Public architecture information"); InfoRow("RAM", "${device.ramAvailable} free", "${device.ramTotal} total"); InfoRow("Storage", "${device.storageFree} free", "${device.storageUsed} used / ${device.storageTotal} total"); InfoRow("Display", device.resolution, device.refreshRate); InfoRow("Uptime", device.uptime, "Since last reboot"); InfoRow("Network", device.network, "Active network status") } }
}

@Composable private fun AppSettings(context: Context, hasHistory: Boolean, clearHistory: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    Scroll {
        Section("Settings") {
            ActionRow("Usage Access", "Open Android's optional usage access screen", Icons.Default.BarChart) { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            InfoRow("Sampling", "On battery and screen broadcasts", "No polling loop; Android reports changes")
            InfoRow("Data", "On-device only", "Battery history is stored locally in Room")
            InfoRow("Brand", "Battery Doctor", "Designed by Zkofficial")
            InfoRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", "Installed application version")
            if (hasHistory) ActionRow("Clear measurement history", "Delete locally stored battery samples", Icons.Default.Delete) { confirmClear = true }
            else InfoRow("Measurement history", "No samples stored", "Battery measurements remain on this device until you clear them")
        }
        Notice("About unavailable data", "Design capacity, cycle count, per-app battery attribution, and charge-limit control depend on OEM hardware or privileged APIs. Battery Doctor never fabricates these values.")
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear measurement history?") },
        text = { Text("This deletes Battery Doctor's local samples and cannot be undone. It does not change Android battery data or other app data.") },
        confirmButton = { TextButton(onClick = { clearHistory(); confirmClear = false }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
    )
}

@Composable private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); Card(colors = CardDefaults.cardColors(containerColor = Card), shape = RoundedCornerShape(20.dp)) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content) } } }
@Composable private fun Metric(title: String, value: String, icon: ImageVector, modifier: Modifier) { Card(modifier, colors = CardDefaults.cardColors(containerColor = Card), shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(16.dp)) { Icon(icon, null, tint = Mint); Spacer(Modifier.height(10.dp)); Text(title, color = Muted, style = MaterialTheme.typography.labelMedium); Text(value, fontWeight = FontWeight.Bold) } } }
@Composable private fun Recommendation(title: String, body: String, icon: ImageVector, onClick: () -> Unit) { Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = Card), shape = RoundedCornerShape(18.dp)) { Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF203632)), Alignment.Center) { Icon(icon, null, tint = Mint) }; Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Bold); Text(body, color = Muted, style = MaterialTheme.typography.bodySmall) }; Icon(Icons.Default.ChevronRight, "Open $title", tint = Muted) } } }
@Composable private fun ActionRow(title: String, detail: String, icon: ImageVector, onClick: () -> Unit) { Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = Mint); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall) }; Icon(Icons.Default.ChevronRight, "Open $title", tint = Muted) } }
@Composable private fun InfoRow(label: String, value: String, detail: String) { Column { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(label, color = Muted); Text(value, fontWeight = FontWeight.SemiBold) }; Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall) } }
@Composable private fun Notice(title: String, body: String) { Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF182B29)), shape = RoundedCornerShape(18.dp)) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) { Icon(Icons.Default.Info, null, tint = Mint); Spacer(Modifier.width(12.dp)); Column { Text(title, fontWeight = FontWeight.Bold); Text(body, color = Muted, style = MaterialTheme.typography.bodySmall) } } } }
@Composable private fun MiniChart(values: List<Int>) { Canvas(Modifier.fillMaxWidth().height(100.dp)) { if (values.size > 1) { val min = values.min().toFloat(); val max = values.max().toFloat().coerceAtLeast(min + 1); val path = Path(); values.forEachIndexed { index, value -> val x = index * size.width / (values.size - 1); val y = size.height - ((value - min) / (max - min) * size.height); if (index == 0) path.moveTo(x, y) else path.lineTo(x, y) }; drawPath(path, Mint, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } else drawLine(Muted, Offset(0f, 50f), Offset(size.width, 50f), 2.dp.toPx()) } }
@Composable private fun CapacityChart(values: List<Double>) { Canvas(Modifier.fillMaxWidth().height(100.dp)) { if (values.size > 1) { val min = values.minOrNull() ?: 0.0; val max = values.maxOrNull()?.coerceAtLeast(min + 1.0) ?: 1.0; val path = Path(); values.forEachIndexed { index, value -> val x = index * size.width / (values.size - 1); val y = size.height - (((value - min) / (max - min)).toFloat() * size.height); if (index == 0) path.moveTo(x, y) else path.lineTo(x, y) }; drawPath(path, Mint, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } else drawLine(Muted, Offset(0f, 50f), Offset(size.width, 50f), 2.dp.toPx()) } }
private fun formatMah(value: Double): String = "${value.roundToInt()} mAh"
private fun formatObservation(minutes: Long): String = when {
    minutes <= 0 -> "Not enough data"
    minutes < 60 -> "$minutes min"
    else -> "${minutes / 60}h ${minutes % 60}m"
}
