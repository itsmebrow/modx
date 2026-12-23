# Opt-in CineFlix UI fixture catalog

Normal debug and release builds keep the existing catalog. Only the debug build explicitly compiled with `-PcineflixUiFixtures=true` uses original synthetic catalog data. Release uses an inert stub; it does not include fixture artwork, media URLs, or a test switch.

- Prepare original test media: `bash scripts/prepare_ui_fixture.sh`
- Serve on the test runner: `python3 -m http.server 8765 --bind 127.0.0.1 --directory ui-audit/local-media`
- Connect the disposable emulator: `adb reverse tcp:8765 tcp:8765`
- When a test build is authorized, build `:app:assembleDebug -PcineflixUiFixtures=true` and install that APK on a clean emulator.

The synthetic catalog contains poster art, a hero carousel, ranked shelves, movie and series details, episode lists, simulated language metadata, two actual locally generated video resolutions and a test subtitle. The audio labels are UI fixtures, not real language tracks. The player depends on the local fixture server; no external media or provider access bypass is involved. App account/update services remain unchanged. This branch is staged; compile and emulator verification are pending.
