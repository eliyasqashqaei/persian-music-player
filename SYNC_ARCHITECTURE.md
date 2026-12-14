# Multi-server storage architecture

The Android app is designed to work offline first and to use zero, one, or many independent storage servers.

## Principles

- Local music files never leave the device.
- Server IDs are stable UUIDs and are independent of hostnames/URLs.
- Each lyric record retains its source server ID, language, revision, and update time.
- Servers are queried independently. One unavailable provider does not block the others.
- Reads can aggregate results from all enabled readable providers.
- Writes require one explicit destination server ID. No implicit broadcast writes.
- Equal-time, different-content results are returned as conflicts; the app must ask the user or preserve both versions instead of silently overwriting.
- A server can be disabled or removed without deleting local songs or data on other servers.
- The local database/cache remains the offline source of truth for playback.

## Provider API v1

Every provider must implement:

- `GET /api/v1/health`
- `GET /api/v1/lyrics/{trackKey}?language=fa`
- `POST /api/v1/lyrics`

The expected JSON contract and client implementation are documented in
`ServerCoordinator.kt`. Provider-specific authentication will be added through
an Android Keystore-backed credential vault; secrets must never be embedded in
the APK or committed to Git.

## Adding another provider later

1. Obtain its HTTPS base URL.
2. Confirm that it implements the v1 endpoints (or add a small adapter for its API).
3. Register it with a unique server ID, role, read/write permissions, and priority.
4. Test health and read access before enabling writes.
5. Keep write permission disabled unless that provider is intended to receive edits.

A free host may sleep, impose quotas, or delete inactive data. The app must treat
availability and capacity as provider-specific and must not assume free storage
is permanent.
