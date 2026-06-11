# movex.geo — Android sample

Minimal Jetpack Compose app that exercises every public surface of the
[`com.movexgeo:sdk`](https://central.sonatype.com/artifact/com.movexgeo/sdk)
Android library. The app pulls the SDK as a normal Maven Central
artefact — there is **no local SDK substitution** in this repo; the
sample is meant to mirror what a real integrator would do.

## Prerequisites

| Tool | Version |
|---|---|
| Android Studio | Koala (2024.1.1) or newer |
| JDK | 17 (bundled with current Android Studio) |
| Android SDK | platform 35, build-tools 35.0.0, NDK not required |
| Emulator / device | API 24+ (Android 7.0+); API 30+ recommended for the full permission flow |

The Gradle wrapper handles everything else — no need to install Gradle yourself.

## Quick start (local dev backend)

The sample defaults target the same local stack the [movex-geo](https://github.com/city-mall/movex-geo)
repo runs via `./test/e2e/fasttrack.sh` / `make dev-up`. The emulator
reaches the host machine at `http://10.0.2.2:8090` (the magic
`10.0.2.2` is the emulator's view of the host's `localhost`).

1. Bring up the backend on your Mac:
   ```sh
   cd <path-to-movex-geo>
   KEEP_RUNNING=1 ./test/e2e/fasttrack.sh
   ```
2. Boot an emulator (Android Studio → Device Manager → Play, or
   `emulator -avd <your-avd>`).
3. From this directory:
   ```sh
   ./gradlew :app:installDebug
   adb shell am start -n com.movexgeo.example/movex.geo.example.MainActivity
   ```
   Or just open this folder in Android Studio and hit ⌘R.
4. In the app: grant location → tap **Initialize** → **Verify**
   (Identity should show `tier: paid`) → **Track once** (Bengaluru
   default) → watch the events poll surface the entered_geofence event.

Default dev key wired in: `pub_live_devkey_paid`. Override via the
command line — see *Overriding key + endpoint* below.

## Quick start (production endpoint)

```sh
./gradlew :app:installDebug \
    -PmovexGeoKey=pub_live_<your-published-key> \
    -PmovexGeoEndpoint=production
```

`production` resolves to `https://movex.citymall.live` (the
path-routed single host). Cert pinning is currently disabled at the
SDK level pending real SPKI hashes — re-enable post-cluster-deploy.

## Overriding key + endpoint

The app reads two `buildConfigField` values:

| Field | Default | Override flag |
|---|---|---|
| `MOVEX_GEO_KEY` | `pub_live_devkey_paid` | `-PmovexGeoKey=...` |
| `MOVEX_GEO_ENDPOINT` | `localDev` (= `http://10.0.2.2:8090/8091/8093`) | `-PmovexGeoEndpoint=production` |

Both are baked into the APK at build time. For a quick A/B against
two endpoints, do two installs into the same emulator with different
applicationIds via gradle property overrides, or use product flavours
if you need more.

## What the sample exercises

- `MovexGeo.initialize(...)` + `setUserId(...)` + `setMotionStateMachineEnabled(...)`
- Permission flow per OS version (Android 24 → 35), including the
  background-location route to Settings on API 30+
- `verify()` → resolves the key against the configured auth endpoint
- `trackOnce(lat, lng)` for a single ping
- `startTracking(preset)` / `stopTracking()` with the full preset
  matrix (`EFFICIENT` / `RESPONSIVE` / `ADAPTIVE` / `CONTINUOUS`)
- `onEvents { ... }` + `onLocations { ... }` callbacks with a live
  tail in the UI
- `drainBuffer()` for the offline ring
- `BatteryHarness` — a 24h drain measurement scaffold ready for
  custom telemetry hooks

## Notes

- The dev backend uses HTTP; the app's `network_security_config.xml`
  whitelists `10.0.2.2`, `10.0.3.2` (Genymotion's host), and
  `localhost`. Production builds bypass this entirely — pinned HTTPS.
- The SDK self-declares its mandatory location + FGS permissions in
  its own AndroidManifest.xml; the merger picks them up. The host app
  only declares app-specific bits (`network_security_config`, theme).
- `ACTIVITY_RECOGNITION` is **host-opt-in** as of 2.0.0 — add to your
  manifest if you want activity attribution in `LocationFix.activity`.
  Not included in the sample because most fleets don't need it.

## Troubleshooting

| Symptom | Likely cause |
|---|---|
| `Could not find com.movexgeo:sdk:2.0.0` | Maven Central propagation lag (rare) — wait a few minutes or use `--refresh-dependencies` |
| `Unable to resolve host "10.0.2.2"` from the emulator | Backend isn't running on the host — `make dev-up` in the movex-geo repo |
| `network: failed to connect` from the app | Wrong endpoint preset; double-check `MOVEX_GEO_ENDPOINT` baked into the build |
| `auth.invalid` | The key in `MOVEX_GEO_KEY` doesn't exist in the backend's `admin.api_keys` |
| App installs but no events ever appear in the Log | Permission denied for background location; trace via `adb shell dumpsys location \| grep -i location` |
