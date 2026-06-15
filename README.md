# movex.geo SDK sample apps

Working integration examples of the **movex.geo** SDK for each
supported platform. Each subdirectory is a self-contained app that
depends on the SDK as a published artefact — the same way you would
integrate it into your own application.

| Platform | Path | SDK artefact | Status |
|---|---|---|---|
| Android | [`android/`](android/) | `com.movexgeo:sdk:2.0.0` (Maven Central) | ✅ ready |
| iOS | [`ios/`](ios/) | `MovexGeoSDK` (SwiftPM) | coming soon |
| React Native | [`react-native/`](react-native/) | `@movexgeo/react-native-movex` (npm) | coming soon |

## How to use this repo

1. Sign up at [movex.geo](https://movex.geo) to provision a project.
   You'll get a `pub_live_…` publishable key and a `sk_live_…` server
   secret.
2. Open the README in the folder for your target platform — it walks
   through adding the SDK to your app step by step.
3. Use the sample app inside that folder as a working reference for
   each integration step.

## License

MIT — see [LICENSE](LICENSE).
