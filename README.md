# Shomer Camera

The camera app of the Shomer ROM for the TCL Flip 2 (4058G, Android 11,
240x320 screen, D-pad and soft keys, no touch screen).

Package name: `com.shomer.camera`

It is a modified version of
[Aperture - BlackBerry Edition](https://github.com/nozerorma/aperture-blackberry),
which is itself based on [LineageOS Aperture](https://github.com/LineageOS/android_packages_apps_Aperture)
(CameraX).

## What it does

- Three modes: **QR**, **Photo** and **Video**. D-pad Left/Right move between
  them (no wrap-around); D-pad Up/Down zoom. The app always opens in Photo on
  the back camera.
- **OK** takes a photo, starts/stops a video, or acts on a scanned code. OK
  during a timer countdown cancels it.
- **Left soft key / Menu**: a key-driven list with the options for the current
  mode (timer, aspect ratio, resolution, capture mode, HDR, filter, video
  quality, frame rate, dynamic range, microphone, stabilization, grid, level
  indicator, gallery, settings).
- **Right soft key** while recording video: pause / resume.
- **QR mode**: the code is shown on screen with what OK will do: copy text or
  links, add a contact or event, open the SMS composer or dialer, add a Wi-Fi
  network, write an e-mail or open maps.
- Back cameras only: the front camera and the flash/torch are removed.
- No Internet permission and no update checker.

## Build

```sh
./gradlew :app:assembleDebug
```

The `debug` build type is non-debuggable and signed with the repository's own
key (`app/keystore/blackberry_aperture.jks`); this is the build Shomer ships.
The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
`./gradlew :app:assembleRelease` (R8 minified, same key) writes
`app/build/outputs/apk/release/app-release.apk`.

QR scanning is built into Shomer Camera. Scanned content is not written to app
logs. The upstream Lens helper source is retained in `lens_launcher/` for
reference, but it is not part of the default Gradle build or Camera APK.

Run the source-level QR privacy and app packaging regression checks without an
Android SDK:

```sh
python3 -B -m unittest discover -s tests -v
```

## Credits

- [LineageOS Aperture](https://github.com/LineageOS/android_packages_apps_Aperture), The LineageOS Project
- [Aperture - BlackBerry Edition](https://github.com/nozerorma/aperture-blackberry), nozerorma
- See [NOTICE](NOTICE) for bundled third-party libraries.

## License

Apache License 2.0, see [LICENSE](LICENSE). The repository follows the
[REUSE](https://reuse.software) layout: per-file SPDX headers, `REUSE.toml`
and the license texts in `LICENSES/` (Apache-2.0, BSD-3-Clause, CC-PDDC).
