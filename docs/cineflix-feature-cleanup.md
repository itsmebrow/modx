# Feature cleanup

Retire the standalone music UI, playback service, provider clients, lyrics client, music entities and DAO. Room migration 2→3 drops only music tables; movie history and favorites remain. Remove inactive inherited sponsor unlock UI, state and preferences. Live TV remains an optional separate feature; rename its old AnyFilm label. Preserve MovieBox Web Resolver and its source attribution, downloads, CineFlix accounts, admin update and tracking. Static source review only; APK compilation and device tests pending.
