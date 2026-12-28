# `:core:sync`

Strictly opt-in network helpers (zero background requests):

- `WebDavSyncClient` — Conflict-free WebDAV backup/merge for Nextcloud, Yandex Disk, or self-hosted NAS with `ETag` / `If-Match` optimistic concurrency (handles HTTP 412 by re-fetching and re-merging, aborts upload on corrupt remote JSON; syncs v8 JSON graph snapshot while local mined media stays on-device).
- `NhkEasyNewsClient` — 6 built-in 100% offline Easy-Japanese news articles (`N4–N3`, zero network traffic; live Japanese websites are read via the built-in WebImmersion browser).
