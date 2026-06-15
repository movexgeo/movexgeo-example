package movex.geo.example

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import movex.geo.Endpoints
import movex.geo.MovexGeo
import movex.geo.MovexGeoEvent
import movex.geo.Permissions
import movex.geo.TrackingPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Sample app showing the full SDK lifecycle with version-aware permission UX.
 *
 * Permission flow handled here:
 *   1. On launch, check foreground location. If missing, request COARSE+FINE
 *      together (lets the user pick approximate-only on API 31+).
 *   2. After foreground location is granted, plan the background-location step.
 *      On API < 29, it's already implicit. On API 29, in-app dialog. On API 30+,
 *      route to Settings — there's no in-app dialog the OS allows.
 *   3. On API 33+, request POST_NOTIFICATIONS so the FGS notification renders.
 *   4. trackOnce / startTracking only run after the relevant permissions are held.
 */
class MainActivity : ComponentActivity() {

    private val state = MutableStateFlow(UiState())

    private val foregroundLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        state.update { it.copy(perms = Permissions.snapshot(this), log = it.log + "fg location: ${if (Permissions.allGranted(results)) "granted" else "denied"}") }
    }

    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        state.update { it.copy(perms = Permissions.snapshot(this), log = it.log + "notifications: ${if (granted) "granted" else "denied"}") }
    }

    private val backgroundLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        state.update { it.copy(perms = Permissions.snapshot(this), log = it.log + "bg location: ${if (granted) "granted" else "denied"}") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Initialize once, sync, no network. Endpoint preset is selected
        //    at build time via -PmovexGeoEndpoint=production|localDev (default
        //    localDev for laptop dev). Production uses path-routed
        //    https://movex.citymall.live; pinning is off until real SPKI hashes
        //    are computed post-deploy (see Endpoints.kt TODO).
        val endpoints = when (BuildConfig.MOVEX_GEO_ENDPOINT) {
            "production" -> Endpoints.production()
            else -> Endpoints()
        }
        MovexGeo.initialize(this, BuildConfig.MOVEX_GEO_KEY, endpoints)
        MovexGeo.setUserId("u_demo")

        // 2. Subscribe BEFORE startTracking so we don't miss early events.
        val sub = MovexGeo.onEvents { event ->
            state.update { it.copy(events = (listOf(event) + it.events).take(100)) }
        }

        state.update { it.copy(perms = Permissions.snapshot(this)) }

        setContent { App(state.asStateFlow(), onAction = ::onAction) }

        // Tear down on Activity destroy. SDK survives process — appropriate
        // for foundation; for fast-track demo we close on stop too.
    }

    private fun onAction(a: Action) {
        when (a) {
            Action.RequestForegroundLocation ->
                foregroundLauncher.launch(Permissions.FOREGROUND_LOCATION)

            Action.RequestNotifications -> {
                if (Build.VERSION.SDK_INT >= 33) {
                    notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    state.update { it.copy(log = it.log + "notifications: implicit on API < 33") }
                }
            }

            Action.RequestBackgroundLocation -> {
                when (val plan = Permissions.planBackgroundLocationRequest(this)) {
                    Permissions.BackgroundLocationOutcome.Granted ->
                        state.update { it.copy(log = it.log + "bg location: already granted") }
                    Permissions.BackgroundLocationOutcome.NeedsForegroundFirst ->
                        state.update { it.copy(log = it.log + "request foreground location first") }
                    is Permissions.BackgroundLocationOutcome.CanRequestRuntime ->
                        backgroundLauncher.launch(plan.permission)
                    Permissions.BackgroundLocationOutcome.NeedsSettings ->
                        state.update { it.copy(log = it.log + "API 30+: open Settings → Permissions → Location → Allow all the time") }
                }
            }

            Action.Verify -> lifecycleScope.launch {
                val r = MovexGeo.verify()
                val msg = r.fold(
                    onSuccess = { "verify OK: tier=${it.tier} project=${it.projectId} features=${it.features}" },
                    onFailure = { "verify FAIL: ${it::class.simpleName} ${it.message}" },
                )
                state.update { it.copy(log = it.log + msg) }
            }

            Action.TrackOnce -> lifecycleScope.launch {
                val r = MovexGeo.trackOnce()
                val msg = r.fold(
                    onSuccess = { "trackOnce OK" },
                    onFailure = { "trackOnce FAIL: ${it::class.simpleName} ${it.message}" },
                )
                state.update { it.copy(log = it.log + msg) }
            }

            is Action.StartTracking -> {
                MovexGeo.startTracking(a.preset)
                state.update { it.copy(tracking = true, preset = a.preset, log = it.log + "tracking: started (${a.preset.name.lowercase()})") }
            }

            Action.StopTracking -> {
                MovexGeo.stopTracking()
                state.update { it.copy(tracking = false, log = it.log + "tracking: stopped") }
            }

            Action.DrainBuffer -> lifecycleScope.launch {
                val before = MovexGeo.bufferedCount()
                val drained = MovexGeo.drainBuffer()
                val after = MovexGeo.bufferedCount()
                state.update {
                    it.copy(
                        bufferedCount = after,
                        log = it.log + "drain: $drained sent (buffer $before → $after)",
                    )
                }
            }

            Action.Diagnose -> lifecycleScope.launch {
                // One-liner per field so it's actually readable in the on-screen log.
                val d = MovexGeo.diagnose()
                val lines = listOf(
                    "— diagnose() —",
                    "permissions.fg=${d.permissions.foregroundLocation} bg=${d.permissions.backgroundLocation} notif=${d.permissions.notification} ar=${d.permissions.activityRecognition}",
                    "battery: ignored=${d.batteryOptimizationsIgnored} oemSettings=${d.hasOemBatterySettings}",
                    "provider=${d.locationProvider} gms=${d.gmsAvailable} hms=${d.hmsAvailable}",
                    "autostart=${d.autostartOnBoot} buffered=${d.bufferedFixCount}",
                    "device=${d.manufacturer}/${d.model} sdk=${d.sdkVersion}",
                )
                state.update { it.copy(log = it.log + lines) }
            }

            Action.ToggleBatteryHarness -> {
                if (state.value.batteryHarnessRunning) {
                    BatteryHarness.stop(this)
                    state.update { it.copy(batteryHarnessRunning = false, log = it.log + "battery harness: stopped (csv at ${BatteryHarness.outputFile(this).absolutePath})") }
                } else {
                    BatteryHarness.start(this)
                    state.update { it.copy(batteryHarnessRunning = true, log = it.log + "battery harness: started — sampling every 15min") }
                }
            }
        }
        // Refresh buffer count on every action.
        lifecycleScope.launch {
            val n = MovexGeo.bufferedCount()
            state.update { it.copy(bufferedCount = n) }
        }
    }
}

// ---- UI state ------------------------------------------------------------

private data class UiState(
    val tracking: Boolean = false,
    val preset: TrackingPreset = TrackingPreset.RESPONSIVE,
    val perms: Permissions.State = Permissions.State(false, false, false),
    val events: List<MovexGeoEvent> = emptyList(),
    val log: List<String> = emptyList(),
    val bufferedCount: Int = 0,
    val batteryHarnessRunning: Boolean = false,
)

private sealed interface Action {
    data object RequestForegroundLocation : Action
    data object RequestNotifications : Action
    data object RequestBackgroundLocation : Action
    data object Verify : Action
    data object TrackOnce : Action
    data class StartTracking(val preset: TrackingPreset) : Action
    data object StopTracking : Action
    data object DrainBuffer : Action
    data object ToggleBatteryHarness : Action
    data object Diagnose : Action
}

// ---- Composables ---------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(stateFlow: StateFlow<UiState>, onAction: (Action) -> Unit) {
    val state by stateFlow.collectAsState()
    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold(
            topBar = { TopAppBar(title = { Text("movex.geo example") }) },
        ) { padding ->
            Column(
                Modifier.padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PermissionsCard(state.perms, onAction)
                PresetPicker(state.preset, state.tracking, onAction)
                ActionRow(state.tracking, onAction)
                BufferCard(state.bufferedCount, onAction)
                BatteryHarnessCard(state.batteryHarnessRunning, onAction)
                DiagnoseCard(onAction)
                EventsList(state.events)
                LogPanel(state.log)
            }
        }
    }
}

@Composable
private fun PermissionsCard(perms: Permissions.State, onAction: (Action) -> Unit) {
    Card {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Permissions (API ${perms.sdkInt})", fontWeight = FontWeight.SemiBold)
            PermRow("foreground location", perms.foregroundLocation) {
                onAction(Action.RequestForegroundLocation)
            }
            PermRow("background location", perms.backgroundLocation) {
                onAction(Action.RequestBackgroundLocation)
            }
            PermRow("notifications (FGS)", perms.notification) {
                onAction(Action.RequestNotifications)
            }
        }
    }
}

@Composable
private fun PermRow(label: String, granted: Boolean, onRequest: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(if (granted) Color(0xFF7AA2F7) else Color(0xFFF7768E), RoundedCornerShape(50))
        )
        Text(label, modifier = Modifier.weight(1f))
        TextButton(onClick = onRequest, enabled = !granted) {
            Text(if (granted) "granted" else "request")
        }
    }
}

@Composable
private fun ActionRow(tracking: Boolean, onAction: (Action) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onAction(Action.Verify) }) { Text("verify") }
        OutlinedButton(onClick = { onAction(Action.TrackOnce) }) { Text("track once") }
        if (tracking) {
            Button(onClick = { onAction(Action.StopTracking) }) { Text("stop") }
        }
    }
}

@Composable
private fun PresetPicker(currentPreset: TrackingPreset, tracking: Boolean, onAction: (Action) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tracking preset", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TrackingPreset.entries.forEach { preset ->
                    val selected = preset == currentPreset && tracking
                    if (tracking) {
                        AssistChip(
                            onClick = { /* preset locked while tracking */ },
                            label = { Text(preset.name.lowercase()) },
                            enabled = selected,
                        )
                    } else {
                        OutlinedButton(onClick = { onAction(Action.StartTracking(preset)) }) {
                            Text(preset.name.lowercase())
                        }
                    }
                }
            }
            Text(
                when (currentPreset) {
                    TrackingPreset.EFFICIENT -> "low-power, ~5min cadence; OS geofencing handles wake-ups"
                    TrackingPreset.RESPONSIVE -> "balanced, 30s–5min on motion (default)"
                    TrackingPreset.ADAPTIVE -> "HIGH_ACCURACY firehose, OR-gated by 10m / 5s (delivery shape)"
                    TrackingPreset.CONTINUOUS -> "high-accuracy, 1–10s; foreground service required"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA3B2),
            )
        }
    }
}

@Composable
private fun BufferCard(count: Int, onAction: (Action) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Offline buffer", fontWeight = FontWeight.SemiBold)
            Text("$count pending", modifier = Modifier.weight(1f), color = Color(0xFF9AA3B2))
            TextButton(onClick = { onAction(Action.DrainBuffer) }, enabled = count > 0) {
                Text("drain now")
            }
        }
    }
}

@Composable
private fun BatteryHarnessCard(running: Boolean, onAction: (Action) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Battery harness", fontWeight = FontWeight.SemiBold)
            Text(
                if (running) "logging every 15min" else "off",
                modifier = Modifier.weight(1f),
                color = Color(0xFF9AA3B2),
            )
            TextButton(onClick = { onAction(Action.ToggleBatteryHarness) }) {
                Text(if (running) "stop" else "start")
            }
        }
    }
}

@Composable
private fun DiagnoseCard(onAction: (Action) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Diagnostics", fontWeight = FontWeight.SemiBold)
            Text(
                "permissions + battery + provider",
                modifier = Modifier.weight(1f),
                color = Color(0xFF9AA3B2),
            )
            TextButton(onClick = { onAction(Action.Diagnose) }) {
                Text("dump")
            }
        }
    }
}

@Composable
private fun EventsList(events: List<MovexGeoEvent>) {
    Card(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 240.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text("Events (${events.size})", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            if (events.isEmpty()) {
                Text("no events yet — start tracking and walk into a registered fence", style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(events, key = { it.eventId }) { e ->
                        Text(
                            "${e.eventType}  ${e.geofenceId.orEmpty()}  acc=${e.accuracyM.toInt()}m",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LogPanel(log: List<String>) {
    Card(Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 200.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text("Log", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(log.takeLast(40)) { line ->
                    Text(line, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF9AA3B2))
                }
            }
        }
    }
}
