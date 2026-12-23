# CineFlix Android UI audit

Runs the actual existing debug APK on a clean Android 14 emulator. No release signing key, no app source changes, no production publishing. The workflow is limited to the dedicated test branch. On each test run it selects the latest successful cineflix-debug-test build unless a specific run ID is supplied.

Artifacts include the source build SHA, APK hash, screenshots, UI XML, bounded screen recordings, crash log, JSON results and a human-readable summary. A control that could not be reached is reported as NOT_REACHED, not as a passing test. This first version checks startup, guest onboarding, home scroll, categories, download tabs, profile, library and search. Details, playback, downloads and login require stable UI selectors and authorized test data; they are not asserted by this initial smoke suite.

To run again, rerun this workflow or push a new commit to test/cineflix-ui-audit. GitHub workflow_dispatch discovery may require the workflow to exist on the default branch; the dedicated branch push trigger is sufficient for this initial run. No app build is needed if a valid APK artifact already exists. Artifact expiry may require a new debug build.

## Media and connectivity diagnostics

The runner installs and verifies FFmpeg/FFprobe before booting Android, generates an original 45-second test clip, and validates transfer size in the disposable debug app's private directory. The offline player is verified only if its elapsed-time display advances. Neutral DNS/HTTPS probes and sanitized app exception-category counts are collected; no credentials, raw requests, or alternate provider access methods are exported. Errors fail the job; unreachable screens and unavailable external catalog data appear as partial/blocked coverage in the report, not proof of app success. App code, backend and signing remain unchanged.
