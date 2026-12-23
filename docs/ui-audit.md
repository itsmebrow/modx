# CineFlix Android UI audit

Runs the actual existing debug APK on a clean Android 14 emulator. No release signing key, no app source changes, no production publishing. The workflow is limited to the dedicated test branch. On each test run it selects the latest successful cineflix-debug-test build unless a specific run ID is supplied.

Artifacts include the source build SHA, APK hash, screenshots, UI XML, bounded screen recordings, crash log, JSON results and a human-readable summary. A control that could not be reached is reported as NOT_REACHED, not as a passing test. This first version checks startup, guest onboarding, home scroll, categories, download tabs, profile, library and search. Details, playback, downloads and login require stable UI selectors and authorized test data; they are not asserted by this initial smoke suite.

To run again, rerun this workflow or push a new commit to test/cineflix-ui-audit. GitHub workflow_dispatch discovery may require the workflow to exist on the default branch; the dedicated branch push trigger is sufficient for this initial run. No app build is needed if a valid APK artifact already exists. Artifact expiry may require a new debug build.
