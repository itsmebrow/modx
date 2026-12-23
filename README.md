<img src="assets/cineflix.svg" alt="CineFlix icon" width="88" />

# CineFlix for Android

CineFlix brings browsing, video playback, offline downloads and Live TV together in one Android app. This branch uses MovieBox for the main catalogue. Channel availability depends on the configured sources.

## Build and test

Use JDK 17, Android SDK platform 36.1 and Build Tools 36.0.0. Set ANDROID_HOME to your SDK location or configure sdk.dir in local.properties.

    git clone --branch cineflix-stable https://github.com/itsmebrow/modx.git
    cd modx
    bash ./gradlew :app:testDebugUnitTest :app:assembleDebug

Windows users can run the same tasks with gradlew.bat. The APK is at
<code>app/build/outputs/apk/debug/app-debug.apk</code> in the working tree after the build.
The test report is at <code>app/build/reports/tests/testDebugUnitTest/index.html</code>.

## Try it alongside an existing installation

Android requires matching signing certificates for an in-place update. To keep an existing installation and test a separately signed build, run the following command.

    bash ./gradlew -PcineflixPreview=true :app:assembleDebug

The resulting **CineFlix Test** APK uses a separate application ID and its own private data. It writes to the same build output path as the standard debug APK. Shared Movies folders may be visible to both apps if Android grants access. Keep existing media in place during testing.

## Downloads and updates

New downloads use the CineFlix folder in the selected storage location. The scanner also checks earlier AnyFilm and Genga World locations without moving files. Existing background work, notification channel settings and download records retain their identifiers.

For official builds, keep the existing application ID and signing key. Follow the [update guide](UPDATES.md) for versioning, APK naming and [GitHub Releases](https://github.com/itsmebrow/modx/releases).

## Report a problem

Under **Settings → About & Community**, tap **Share a support report**. Choose an app and a recipient, add the steps that caused the problem and review the message before sending. The template includes the app and Android versions. Leave out passwords, account details and private URLs.

## Credits

CineFlix builds on [AnyFilm](https://github.com/solo12345689/AnyFilm) by [solo12345689](https://github.com/solo12345689). Additional upstream references are recorded in the source files.
