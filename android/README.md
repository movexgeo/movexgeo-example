# movex.geo — Android integration guide

Step-by-step guide to adding the movex.geo Android SDK to your app.
The sample app in this folder is a complete working reference — every
code snippet below points to the exact file and line in
[`app/src/main/kotlin/movex/geo/example/MainActivity.kt`](app/src/main/kotlin/movex/geo/example/MainActivity.kt).

## Prerequisites

| | |
|---|---|
| Min Android API | 24 (Android 7.0) |
| Compile / target SDK | 35 (Android 14) |
| Kotlin | 2.0+ |
| Android Studio | Koala (2024.1.1) or newer |
| JDK | 17 |

## 1. Add the dependency

In your app module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.movexgeo:sdk:2.0.0")
}
```

The SDK lives on Maven Central. Make sure `mavenCentral()` is in your
`settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
```

→ Reference: [`app/build.gradle.kts`](app/build.gradle.kts) +
[`settings.gradle.kts`](settings.gradle.kts).

## 2. Get your publishable key

Sign up at [movex.geo](https://movex.geo) to create a project. You'll
get two keys:

- `pub_live_…` — for the mobile client (this SDK). Safe to ship.
- `sk_live_…` — server-only secret. **Never ship in your app.**

## 3. Initialize the SDK

In your `Application.onCreate()` (or before first use):

```kotlin
import movex.geo.Endpoints
import movex.geo.MovexGeo

MovexGeo.initialize(
    context = applicationContext,
    publishableKey = "pub_live_…",
    endpoints = Endpoints.production(),
)
MovexGeo.setUserId("u_42")   // your end-user id; optional
```

`initialize` is synchronous — no network call. The first
network-bearing call (`verify`, `trackOnce`, `startTracking`) is what
surfaces an invalid key.

→ Reference: [`MainActivity.kt:81-82`](app/src/main/kotlin/movex/geo/example/MainActivity.kt).

## 4. Request runtime permissions

The SDK **does not auto-prompt** for permissions. Use the standard
`ActivityResultContracts` flow.

### Foreground location (required for all presets)

```kotlin
private val foregroundLauncher = registerForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
) { results -> /* check the map */ }

// trigger when ready:
foregroundLauncher.launch(arrayOf(
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.ACCESS_FINE_LOCATION,
))
```

→ Reference: [`MainActivity.kt:51-55`](app/src/main/kotlin/movex/geo/example/MainActivity.kt) (launcher),
[`MainActivity.kt:100`](app/src/main/kotlin/movex/geo/example/MainActivity.kt) (call site).

### Background location (Android 10+ — for tracking when the app is backgrounded)

The OS rules for requesting `ACCESS_BACKGROUND_LOCATION` change by
version. The SDK's `Permissions.planBackgroundLocationRequest(context)`
helper hides this — call it and follow the returned `Outcome`:

```kotlin
when (val plan = Permissions.planBackgroundLocationRequest(this)) {
    Permissions.BackgroundLocationOutcome.Granted          -> { /* already on */ }
    Permissions.BackgroundLocationOutcome.NeedsForegroundFirst -> { /* request foreground first */ }
    is Permissions.BackgroundLocationOutcome.CanRequestRuntime  -> backgroundLauncher.launch(plan.permission)
    Permissions.BackgroundLocationOutcome.NeedsSettings    -> { /* open app settings — OS forbids the dialog */ }
}
```

→ Reference: [`MainActivity.kt:111-120`](app/src/main/kotlin/movex/geo/example/MainActivity.kt).

### Notifications (Android 13+ — for the persistent foreground-service notification)

```kotlin
notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
```

→ Reference: [`MainActivity.kt:57-61`](app/src/main/kotlin/movex/geo/example/MainActivity.kt).

## 5. Verify your key works

```kotlin
lifecycleScope.launch {
    val info = MovexGeo.verify()   // GET /v1/me
    Log.d("MovexGeo", "project=${info.projectId} tier=${info.tier}")
}
```

If this resolves without an exception, your key is good. Common
exception cases: `MovexGeoError.Auth.Invalid` (wrong key),
`MovexGeoError.Auth.Revoked` (key was disabled in the dashboard),
`MovexGeoError.Network` (connectivity / wrong endpoint).

→ Reference: [`MainActivity.kt:124`](app/src/main/kotlin/movex/geo/example/MainActivity.kt).

## 6. Send a single location ping

For accuracy-critical moments (delivery marking, OTP scan, etc.):

```kotlin
lifecycleScope.launch {
    val resp = MovexGeo.trackOnce()
    // resp.accepted == true on HTTP 2xx
}
```

`trackOnce()` reads from `LocationManager` itself; pass explicit
coordinates with `trackOnce(lat, lng, accuracyM)` if you already have
a fix.

→ Reference: [`MainActivity.kt:133-136`](app/src/main/kotlin/movex/geo/example/MainActivity.kt).

## 7. Continuous tracking

```kotlin
import movex.geo.TrackingPreset

MovexGeo.startTracking(preset = TrackingPreset.RESPONSIVE)
// later:
MovexGeo.stopTracking()
```

Preset matrix:

| Preset | Use case | Battery target |
|---|---|---|
| `EFFICIENT` | "Did device wake up today" | ≤ 1.5%/day |
| `RESPONSIVE` | Default rider / fleet tracking | ≤ 6%/day |
| `ADAPTIVE` | Delivery / dispatch heartbeat | ≤ 7%/day |
| `CONTINUOUS` | Active trip / navigation | "as the radio allows" |

The motion state machine is on by default — GPS is suppressed while
the device is stationary, saving 40-60% battery on parked-heavy days.
Pass `MovexGeo.setMotionStateMachineEnabled(false)` before
`startTracking()` to fall back to the always-on path.

→ Reference: [`MainActivity.kt:142, 147`](app/src/main/kotlin/movex/geo/example/MainActivity.kt) (calls),
[`MainActivity.kt:296-322`](app/src/main/kotlin/movex/geo/example/MainActivity.kt) (preset picker UI).

## 8. Receive geofence + trip events

```kotlin
val sub = MovexGeo.onEvents { event ->
    when (event.eventType) {
        "user.entered_geofence" -> handleEntry(event.geofenceId)
        "user.exited_geofence"  -> handleExit(event.geofenceId)
        "trip.arrived"          -> handleArrival(event.tripId)
        // ... other event types
    }
}
// when done: sub.remove()
```

The SDK long-polls `GET /v1/events` every 5s under the hood. Each
event has a deterministic `event_id` so you can safely dedupe on the
server.

→ Reference: [`MainActivity.kt:85-88`](app/src/main/kotlin/movex/geo/example/MainActivity.kt).

## 9. Stream raw location fixes (optional)

```kotlin
val sub = MovexGeo.onLocations { fix ->
    // fix.lat, fix.lng, fix.accuracyM, fix.tsEvent, fix.source
}
```

Useful for rendering a live map or driving custom logic on top of
the SDK's fix stream.

## 10. Offline buffer

When the device loses connectivity, the SDK queues fixes (10k-entry
ring buffer) and drains them automatically when the network returns.
You can also drain manually:

```kotlin
val queued = MovexGeo.bufferedCount()
val drained = MovexGeo.drainBuffer()
```

→ Reference: [`MainActivity.kt:152-154`](app/src/main/kotlin/movex/geo/example/MainActivity.kt).

## 11. Diagnostics

For a "service status" screen or support ticket attachment:

```kotlin
val d = MovexGeo.diagnose()
// d.permissions, d.batteryOptimizationsIgnored, d.gmsAvailable,
// d.locationProvider, d.bufferedFixCount, d.sdkVersion, etc.
```

→ Reference: [`MainActivity.kt:165`](app/src/main/kotlin/movex/geo/example/MainActivity.kt).

## Running the sample app

1. Open this folder in Android Studio.
2. Edit [`app/build.gradle.kts`](app/build.gradle.kts) — replace the
   default `MOVEX_GEO_KEY` with your `pub_live_…` key:
   ```kotlin
   buildConfigField(
       "String", "MOVEX_GEO_KEY",
       "\"${project.findProperty("movexGeoKey") ?: "pub_live_<your-key>"}\"",
   )
   ```
3. Click ▶ Run, or from the command line:
   ```sh
   ./gradlew :app:installDebug
   ```

## Production checklist

- `targetSdk = 35` (Play Store requirement as of 2025)
- Background location flow tested on a fresh install (the OS prompts
  only once)
- `ACTIVITY_RECOGNITION` opted in to your manifest if you want
  `LocationFix.activity` populated
- Verify the kill-survival path: `adb shell am kill <your-package>`
  and confirm tracking resumes
- Remove any debug logs that print the `pub_live_…` key

## Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `Could not find com.movexgeo:sdk:2.0.0` | Add `mavenCentral()` to your `settings.gradle.kts` repositories block |
| `MovexGeoError.Auth.Invalid` | Wrong / typo'd `pub_live_…` key |
| `MovexGeoError.Network: failed to connect` | Check `Endpoints.production()` is correct; check device has internet |
| App installs but no events appear | Background location permission denied; check with `MovexGeo.diagnose().permissions` |
| Tracking stops after app is swipe-killed | Foreground-service path requires the notification permission on Android 13+ |
| Battery drains faster than expected | Use `EFFICIENT` or `ADAPTIVE` preset; confirm motion FSM is on (`setMotionStateMachineEnabled(true)`, the default) |
