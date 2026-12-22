# Staging hardening

- Use normal Android heap, 10%/20% image memory cache, reduced concurrent image work and disk-cache budget. Device testing required.
- Remove unused developer lockout/password/bypass UI and external mock-host preference. Retain in-process catalog router and existing country detection; no provider auth changes.
- Remove fabricated detail/episode/stream error fallback; return an explicit error instead. Reject empty/sample stream URLs in selection; show known quality choices while loading. Not a complete player redesign.
- Room migrations 1→2→3 retained; destructive fallback removed. Unknown schema versions will require an explicit migration.
- Presence stop removes only its own record and no longer disconnects/purges the shared Firebase client. Announcement read failure/timeout will not indefinitely suppress Telegram. Server-side count rules unchanged.
- Keep global cleartext compatibility pending inventory of actual HTTP-only live-TV/cast endpoints and device validation; account/OTP/update HTTPS clients remain separate. Do not claim security policy complete.
- No build, backend deployment, live OTP or device-limit enforcement tests performed.

Second pass: TLS-only policy for CineFlix account, Firebase, Google and release hosts while preserving HTTP live-channel compatibility; account token listener and bounded OTP response; opt-in mobile lease gate; downloadable-source validation and exact-quality unit test. No build or tests run. Global HTTP remains allowed for other hosts, device limit flag defaults false, and production deployment is pending.
