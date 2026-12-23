# CineFlix Android updates

Both the app and its background worker read the latest published stable release from
[itsmebrow/modx](https://github.com/itsmebrow/modx/releases). The legacy version.json
file is inactive. A repository with no published release produces no update prompt.

## Publish a compatible update

1. Increment versionCode and set versionName in app/build.gradle.kts.
2. Run the unit tests and produce a release APK with the existing application ID and signing key.
3. Use a stable tag such as `v4.11`. Attach one signed APK named `CineFlix-16.apk`
   when versionCode is 16. Include the release notes in the GitHub release body.
4. Test an upgrade from the previous signed APK and check that history and downloads survive.

Drafts, prereleases, foreign download links and version codes at or below the installed
build are ignored. The installer opens only after the download size, package, version code
and current signing certificates match. A debug build usually has a different signer from
a release build. Signing key rotation needs a separate migration plan.

An unavailable update service never blocks playback or downloads.
