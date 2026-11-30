# Wallpapers

Wallpapers is an offline wallpaper selector for Android 14 and later. Frame a photo once, keep it in your carousel, and apply it to your lock screen, home screen, or both.

## Install

Download the APK from [GitHub Releases](https://github.com/vHydraLabs/Wallpapers/releases). Version 1.3.0 is a debug-signed build. You can install it over earlier builds signed by vHydraLabs with the same key. Android may ask you to allow installation from the app that opened the download.

## Use Wallpapers

1. Tap **+** and choose a photo in the Android Photo Picker.
2. Pinch to zoom, drag to frame, and switch between the lock and home previews. Tap **Save** to add the wallpaper to your collection.
3. Swipe to a saved wallpaper and tap its card to apply it. Android may open the system wallpaper editor for final confirmation.
4. Open **Settings** to preview **Liquid Glass**, **Material 3 Expressive**, or **Xiaomi HyperOS** and save your choice. Liquid Glass also lets you adjust refraction strength and edge width.

Wallpapers keeps a private copy of each imported photo and stores its framing separately. Moving or deleting the gallery original leaves the saved wallpaper available. Uninstalling the app or clearing its data removes the collection.

The interface supports English, Spanish, Czech, Russian, and German. The optional invisible launcher widget opens a confirmation where a two-second hold launches Wallpapers.

## Build from source

Use JDK 17 and the Android SDK with Platform 35 installed. Open the repository in Android Studio, or run the included Gradle wrapper from the project root.

```sh
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To run the instrumented tests, connect an Android 14 or newer device or emulator and run the following command.

```sh
./gradlew :app:connectedDebugAndroidTest
```

The Kotlin source is under `app/src/main/java/studio/wallpapers`. Compose renders the carousel and editor. Room stores the collection, DataStore stores appearance preferences, and the Liquid Glass renderer samples the backdrop with an AGSL runtime shader.

## License

The original Wallpapers source is available under the [MIT License](LICENSE). Libre Caslon Text is distributed under the [SIL Open Font License 1.1](app/src/main/assets/fonts/Caslon-OFL.txt). The AndroidX Material 3 motion tokens and the Gradle wrapper use the [Apache License 2.0](app/src/main/assets/licenses/AndroidX-Material3.txt).

## Publish a version

Keep the signed APK outside the source branch. Add the release notes as `releases/vX.Y.Z.md` on `main`, then create a `publish/vX.Y.Z` branch from that revision. Make one staging commit with the gzip-compressed APK in `distribution/wallpapers.apk.gz` and its SHA-256 checksum in `distribution/SHA256SUMS`. The checksum should name the uncompressed file `wallpapers-X.Y.Z-debug.apk`.

Pushing the staging branch runs the release workflow. It verifies the checksum, Android signature, package ID and version, then publishes the APK and checksum on a GitHub Release tagged at the source revision.
