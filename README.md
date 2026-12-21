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

## ROM requirements (TCL Flip 2)

- A launchable Android 8.0+ (API 26+) build, functional Camera2 provider and rear camera, Android media storage, and D-pad/soft-key mappings. Android supplies ordinary Camera permission and optional microphone and location grants (video audio and geotagging). Old Android through API 28 can require the manifest's legacy storage permissions. The standalone Gradle camera does **not** require a privapp allowlist, platform key, JoySystemUI patch, Google Lens or the optional vendor extension library.
- Media is written through Android's media APIs. The optional `androidx.camera.extensions.impl` vendor library and product/vendor overlays can change the camera capabilities and device-specific behavior; standard capture does not assume those overlays. Verify lens discovery, switching, camera buttons and secure launch on the real Flip 2.
- For full-ROM integration, audit the product-side Soong module in [app/Android.bp](app/Android.bp): it overrides Camera2 and lists product sysconfig entries and a framework QR-default overlay. The overlay points to `com.shomer.camera/.QrScannerActivity`, for ROMs that use that framework resource. The inherited Soong module also still names a Lens helper; it is deliberately not in the default Gradle build. Do not assume those Soong defaults are validated for the TCL image.
- **Android 11 image: ship it as a prebuilt APK.** The Soong module in [app/Android.bp](app/Android.bp) builds against `sdk_version: "36"` and AndroidX/CameraX libraries that an Android 11 source tree does not have, so it cannot be built there. Build the APK with Gradle (see Build) and install it with a prebuilt module instead, for example:

  ```
  android_app_import {
      name: "ShomerCamera",
      apk: "ShomerCamera.apk",
      presigned: true,
      product_specific: true,
      dex_preopt: { enabled: false },
      overrides: ["Camera2"],
      required: ["preinstalled-packages-com.shomer.camera"],
  }
  ```

  Add `ShomerCamera` to `PRODUCT_PACKAGES`. `overrides` leaves the stock AOSP camera (`Camera2`) out of the image; if the image's stock camera has another module name, use that name. It is a normal (not privileged) app, so no `privapp-permissions` file is needed. Keep the `prebuilt_etc` for `preinstalled-packages-com.shomer.camera.xml` (`/product/etc/sysconfig/`, read by Android 11). Two items from the Soong module do nothing on Android 11 and can be left out: `initial-package-stopped-states-com.shomer.camera.xml` (its `initial-package-state` tag came in a later Android) and `ApertureFrameworksBaseOverlay` (Android 11's framework has no `config_defaultQrCodeComponent`). `ApertureLensLauncher` is not part of the Camera APK and is not needed.
- Keep the package `com.shomer.camera`. A private APK update must match the signing identity of the installed copy. Check any ROM camera shortcut or protection against the actual component chosen in that image.

## Android end-to-end checks

Run **Camera Android E2E** in Actions. It runs the existing source and debug unit checks, builds only the Camera app, and launches it on an Android 11 emulator with a synthetic rear camera. The test sends D-pad OK to the enabled shutter and checks for a newly published, nonempty Camera image in MediaStore. It uses an isolated, ephemeral debug key and publishes nothing. This does not verify physical Flip 2 sensor/overlay behavior, secure lock-screen shortcuts, video audio, or external QR handlers.

## Build

JDK 17, Android SDK 36 and the repository's Gradle wrapper.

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
