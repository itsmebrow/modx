# Performance pass

- Room 3→4: preserve data, add timestamp, subjectId and addedAt indexes.
- Downloads: recursive scans every 5 seconds active / 15 seconds idle, immediate initial and completion detection; poll progress separately. Cancel superseded scans.
- Home: suppress duplicate active tab loads, coalesce short overlapping first-page requests, preserve paginated cache, explicit refresh bypass, reduce startup prefetch contention.
- Coil: one image loader/cache/pool per process; fewer low-RAM prefetches.
- Existing R8, lazy layouts, scroll retention, hero pause, player release retained.
- No build yet; compilation, migration test, startup and frame timing pending. Baseline profiles and playback tuning require benchmarks; no speedup claimed.
