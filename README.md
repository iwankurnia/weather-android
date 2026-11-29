# Weather

A personal, ad-free weather app for Android 16, built with Kotlin, Jetpack Compose and Jetpack Glance.

- Design: [docs/superpowers/specs/2026-11-01-weather-app-design.md](docs/superpowers/specs/2026-11-01-weather-app-design.md)
- Every screen and icon: open [docs/superpowers/specs/mockups/all-screens.html](docs/superpowers/specs/mockups/all-screens.html) in a browser.

Weather data by [BMKG](https://data.bmkg.go.id/) and [Open-Meteo.com](https://open-meteo.com/). Air quality by the [World Air Quality Index Project](https://aqicn.org/).

## Building

Open in Android Studio, or run `./gradlew :app:installDebug` with a phone connected.

- **Release:** run `tools/release.sh` on `main`. It bumps the build number in `version.properties` (the APK's versionCode), commits, tags `v<version>` and pushes. GitHub Actions ([release.yml](.github/workflows/release.yml)) then runs the tests, builds and checks the APK, and publishes release `v<version>` with `weather-<version>.apk` attached. To test the workflow without releasing, run it by hand from the Actions tab. The APK is then kept as a workflow artifact.
- **Releases leave out the WAQI token.** The repo and its releases are public, so release APKs show Open-Meteo's modelled air quality. They are signed with the same debug keystore as local builds (repo secret `DEBUG_KEYSTORE_BASE64`), so each one installs as an update.
- **Local APK:** `tools/build-apk.sh` bumps the build number, builds with your token and copies the APK to `dist/weather-<version>.apk`. Nothing leaves this machine.

- **Air quality token:** request a free token at <https://aqicn.org/data-platform/token/> and add `waqi.token=<your token>` to `local.properties`, which git ignores. Without it, air quality falls back to Open-Meteo's modelled reading.
- **Kelurahan list:** `app/src/main/assets/kelurahan.csv` lists the Jabodetabek kelurahan with BMKG's own coordinates, so the app can pick the nearest BMKG forecast. To rebuild it, download `db/wilayah.sql` from [cahyadsn/wilayah](https://github.com/cahyadsn/wilayah) (MIT), then run `python3 tools/build_kelurahan.py wilayah.sql app/src/main/assets/kelurahan.csv`. It takes about 30 minutes, because BMKG allows 60 requests a minute.
