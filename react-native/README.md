# movex.geo — React Native sample

Coming soon. The React Native sample app currently lives inside the
RN package repo at [`sdk/react-native/example/`](https://github.com/city-mall/movex-geo/tree/master/sdk/react-native/example);
mirroring it into this repo (without the local link-back substitution)
is on the to-do list.

When it lands here the layout will be:

```
react-native/
├── README.md
├── package.json                (depends on @movexgeo/react-native-movex from npm, not link:..)
├── tsconfig.json
├── metro.config.js
├── App.tsx
├── android/                    (RN project shell)
└── ios/                        (RN project shell)
```

The standalone version will install
`@movexgeo/react-native-movex@^2.0.0` from npm rather than the
in-repo `file:../sdk/react-native` link the upstream example uses.
