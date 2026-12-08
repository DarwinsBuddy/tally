# Tally

A simple, offline counter app for Android.

- Several named counters, tap to count up or down
- Long-press to rename, reset or delete
- Light and dark mode
- No ads, no tracking, no permissions

Privacy policy: https://darwinsbuddy.github.io/tally/privacy

## Build

```bash
./gradlew assembleDebug
```

For a signed release bundle, create `keystore.properties` (not in git) with
`storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run
`./gradlew bundleRelease`.
