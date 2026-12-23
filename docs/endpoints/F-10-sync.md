# F-10 Sinkronisasi — Endpoint Fitur

Status: done (build+test+lint hijau)

## Implemented

- Room `sync_outbox` table, migration 5 -> 6.
- Idempotent outbox entries for mutations.
- Wallet create/edit/reset/archive mutation enqueue.
- Category create/rename/archive mutation enqueue.
- Transaction create mutation enqueue.
- Budget create/update/delete mutation enqueue.
- Supabase REST push using access bearer token and anon/publishable key.
- Soft-delete semantics for outbox delete operations.
- Periodic WorkManager sync every 15 minutes with network constraint and exponential backoff.
- Supabase pull and upsert into Room for core tables (`wallets`, `categories`, `transactions`, `budgets`).
- Remote conflict resolution using Last-Write-Wins (LWW) based on `updated_at`.
- Persistent `last_synced_at`, status, and error state in `SyncPreferences`.
- Network availability auto-sync and Realtime trigger handler in `RealtimeSyncManager`.
- Sync UI in `More -> Sinkronisasi` (`SyncScreen`) with pending queue counter, failed counter, last sync timestamp, and "Sinkronkan Sekarang" / "Coba Lagi" actions.
- Unit tests covering LWW conflict resolution, unauthorized / unauthenticated handling, and UI state models.

## Wallet Pull Fix

- Remote wallet pull now filters `deleted_at=is.null` and `is_archived=eq.false`.
- Incremental wallet timestamp uses URL-encoded ISO 8601 via `URLEncoder`.
- Archive payload no longer sets `deleted_at=null` unexpectedly.
- Supabase push adds `owner_id` from the authenticated session.
- Room upsert only replaces a wallet that is newer remotely or missing locally.

## Local contract

`OutboxWriter.enqueue(tableName, operation, recordId, payload)`

`SupabaseSyncRepository.syncPending()`

`SupabaseSyncRepository.pullRemote()`

`SupabaseSyncRepository.syncAll()`

`RealtimeSyncManager.triggerSyncNow()`

`SyncWorker`

## Security

- Access token used only at runtime for Authorization bearer.
- `owner_id` added server-side by sync request for insert/upsert operations.
- Publishable/anon key only; no service-role key or database password in app.
- RLS remains required on Supabase tables.
- Unauthorized (401) and unauthenticated states fail safely without data corruption or deleting uncommitted outbox items.

## Verification

```text
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

## Category UUID Mapping Fix

- Legacy local default-category IDs (for example `default-income-salary`) are translated to deterministic owner-scoped UUIDs before push; transaction, budget, and subcategory references use the same mapping.
- Default categories are ensured and pushed before dependent outbox records.
- Default categories and pending outbox category rows are pushed parent-first; categories are pushed before transactions and budgets that reference them.
- Upserts hydrate a complete record snapshot from Room before POST, so partial edit/archive outbox entries do not omit required columns such as `wallets.name`; required fields are validated before network I/O.
- Before any category upsert with a parent, sync recursively upserts the local parent or verifies the mapped parent UUID already exists remotely. JSON `parent_id: null` is treated as a root category.
- Literal JSON/string `null` is normalized to an absent ID and is never hashed into a synthetic parent UUID. This fixes the reported missing parent UUID generated from `<owner_id>:null`.
- Pulled default category UUIDs are translated back to the existing local IDs to prevent duplicate local categories.
