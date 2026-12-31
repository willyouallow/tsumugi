# `:core:sync`

Strictly opt-in network helpers and background scheduling abstractions (zero background telemetry or automatic network calls by default):

- `WebDavSyncClient` — Conflict-free WebDAV backup/merge for Nextcloud, Yandex Disk, or self-hosted NAS with `ETag` / `If-Match` / `If-None-Match: *` optimistic concurrency (handles HTTP 412 by re-fetching and re-merging, aborts upload on corrupt remote JSON; syncs v9 JSON graph, reading progress, and non-secret preferences while local mined media stays on-device).
- `GitHubReleaseChecker` — Strictly on-demand GitHub Releases API semver update checker triggered only when the user taps "Проверить обновления" in Settings.
- `BackgroundTaskScheduler` — Clean Hilt-bound interface decoupling `:feature:*` ViewModels from `:app` `WorkManager` / home-screen widget scheduling, plus pure delay calculation (`computeNextReminderDelayMs`).
- `NhkEasyNewsClient` — 6 built-in 100% offline Easy-Japanese news articles (`N4–N3`, zero network traffic; live Japanese websites are read via the built-in WebImmersion browser).
