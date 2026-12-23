# Video reference UI pass

Based on the supplied MovieBox video frames at 00:08–00:48 and 00:56–02:02. Changes retain the current player engine and production catalog API.

- Mixed generic Trending feeds split into movie and TV shelves while preserving provider order. Native named ranking shelves remain unchanged. Ranked shelf genre tabs are based only on returned genre metadata.
- Home header adopts the hero's ambient color at the start and fades to black on scroll. Header measurements remain stable. Category filter shortcut on non-adult native tabs.
- Filter screen uses compact Genre/Country/Year dropdowns and a More filters dialog. Sort, minimum rating and audio are applied together on confirmation. Premium/access filters are intentionally omitted: no verified entitlement metadata exists in the model.
- Details For You is a lazy vertical 3-column grid; title, resource section and episode tiles are compact. Local ranked shelves open a compact ranking list.
- Performance pass from parent retained. Code staged only; APK compilation and device screenshots pending.
