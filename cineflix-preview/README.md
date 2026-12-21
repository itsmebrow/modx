# CineFlix MovieBox-only UI preview

This is a separate, offline Android project in the MODX test branch.
Package: com.simple.cineflix.preview (not the original CineFlix or MODX app).
CineFlix-inspired black interface, red wordmark, white primary buttons, rotating featured artwork, Home/Movie/Series/Anime tabs, live filtering of local fictional titles, details, sample episodes, local Media3 playback, local video library, profile and settings.

Only MovieBox is named as the intended catalog provider. This preview has no network permission, no API tokens, no MovieBox live catalog or remote playback, no Firebase or external provider code. Sample content is fictional. The quality preference is a UI setting only; local files play their own stored resolution. Audio/quality buttons describe local-media limitations. The offline library opens locally selected videos, not remote downloads. No private CineFlix source or credentials were copied. Existing MODX sources remain in the branch history/root project and are not part of the isolated preview build.

Build using bash ./gradlew -p cineflix-preview :app:assembleDebug. The branch workflow builds only this preview and uploads a debug APK artifact. No public release, no production application or TV changes. The original repository remains unchanged.
