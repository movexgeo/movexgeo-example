# movex.geo — sample apps

Reference integrations of the **movex.geo** SDK for each supported
platform. Each subdirectory is a self-contained app that depends on
the SDK as a published artefact (Maven Central / SwiftPM / npm) —
exactly how a real consumer would integrate.

> **No local SDK substitution.** These samples are intentionally
> decoupled from the SDK source tree. They install the SDK the same
> way your app would. For SDK development against unreleased changes,
> use the in-repo sample at `sdk/<platform>/example/` or
> `sdk/ios/SampleApp/` inside the
> [movex-geo repo](https://github.com/city-mall/movex-geo).

| Platform | Path | SDK artefact | Status |
|---|---|---|---|
| Android | [`android/`](android/) | `com.movexgeo:sdk:2.0.0` (Maven Central) | ✅ ready |
| iOS | [`ios/`](ios/) | `MovexGeoSDK` SwiftPM at `sdk-ios/v2.0.0` | 🟦 coming soon |
| React Native | [`react-native/`](react-native/) | `@movexgeo/react-native-movex@^2.0.0` (npm) | 🟦 coming soon |

## What you'll get

Each app exercises:

- Initialization + key verification (`GET /v1/me`)
- One-shot tracking (`POST /v1/track`)
- Continuous tracking with the full preset matrix
  (`EFFICIENT` / `RESPONSIVE` / `ADAPTIVE` / `CONTINUOUS`)
- The motion state machine (default-on)
- Offline buffer + drain on reconnect
- Event polling (`onEvents`) and raw fix streaming (`onLocations`)
- Permission flow per platform's native model
- Diagnostics snapshot

## Backend prerequisite

The samples default to talking to a local fast-track backend running
on `localhost:8090/8091/8093` — bring it up in a separate terminal
from the [movex-geo](https://github.com/city-mall/movex-geo) repo:

```sh
git clone git@github.com:city-mall/movex-geo.git
cd movex-geo
KEEP_RUNNING=1 ./test/e2e/fasttrack.sh
```

That seeds dev orgs/projects/keys with `pub_live_devkey_paid` (paid
tier) and `pub_live_devkey_shared` (shared tier) — both already
wired as the per-platform defaults.

To point at a deployed backend instead, each platform's README
documents the relevant override:

- Android: `-PmovexGeoEndpoint=production -PmovexGeoKey=pub_live_<your-key>`
- iOS: edit the URLs in the Config section of the running app
- RN: edit `App.tsx`'s `Endpoints` literal

## Repo conventions

- Each platform folder is independently buildable. There's no shared
  build state between them.
- Compiled artefacts (`build/`, `DerivedData/`, `node_modules/`,
  `.gradle/`) are gitignored per-platform.
- Each subdirectory has its own README with the platform-specific run
  flow, troubleshooting, and override docs.

## Getting help

- **SDK questions / bugs**: file an issue on
  [city-mall/movex-geo](https://github.com/city-mall/movex-geo/issues).
- **Sample-app issues** (build failures, instructions unclear): file
  here on `movexgeo/movexgeo-example`.
- **Customer / commercial questions**: contact CityMall.

## License

MIT — see [LICENSE](LICENSE).
