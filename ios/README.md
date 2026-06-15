# movex.geo — iOS sample

Coming soon. The native iOS sample app currently lives inside the SDK
repo at [`sdk/ios/SampleApp/`](https://github.com/city-mall/movex-geo/tree/master/sdk/ios/SampleApp);
mirroring it into this repo (without the local-package substitution) is
on the to-do list.

When it lands here the layout will be:

```
ios/
├── README.md
├── project.yml                 (XcodeGen spec)
└── MovexGeoSandbox/
    ├── MovexGeoSandboxApp.swift
    ├── ContentView.swift
    ├── SDKBridge.swift
    ├── Info.plist
    └── Assets.xcassets/
```

The standalone version will pin the public SwiftPM tag
(`https://github.com/movexgeo/movex-geo-ios` at `sdk-ios/v2.0.0`)
instead of using the local `path: ..` reference the in-repo sample
uses.

Bundle id: `com.movexgeo.sample`.
