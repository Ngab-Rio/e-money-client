# GitHub Issue Draft — F-10 Sinkronisasi

## Title

F-10: Sinkronisasi offline-first, outbox push, remote pull, LWW conflict resolution, dan Realtime trigger

## Labels (suggested)

- `feature`
- `sync`
- `offline-first`
- `android`

## Summary

Lengkapi arsitektur sinkronisasi offline-first F-10 sesuai PRD. Outbox pattern, Room migration 5 -> 6, dan periodic SyncWorker sebelumnya telah diinisiasi; issue ini menyelesaikan remote pull Supabase ke Room untuk tabel inti (`wallets`, `categories`, `transactions`, `budgets`), resolusi konflik Last-Write-Wins (LWW) berdasarkan `updated_at`, trigger auto-sync Realtime/konektivitas, layar UI status antrean sinkronisasi dengan retry, serta verifikasi otorisasi/unauthenticated end-to-end.

## Scope

- Enqueue outbox mutasi idempoten pada pembuatan/pembaruan dompet, kategori, transaksi, dan anggaran.
- WorkManager periodic sync (15 menit) dengan network constraint dan backoff eksponensial.
- Pull data terbaru dari Supabase REST API untuk tabel inti (`wallets`, `categories`, `transactions`, `budgets`) dengan filter `updated_at > last_synced_at`.
- Resolusi konflik Last-Write-Wins (LWW) berdasarkan perbandingan `updated_at` remote terhadap entity lokal.
- Penanganan soft delete (`deleted_at` dan `is_archived`) dari remote ke Room.
- Penyimpanan preferensi status sinkronisasi (`SyncPreferences`: `last_synced_at`, status, dan error message).
- Auto-refresh token auth (`refreshSession`) saat mendeteksi 401 Unauthorized agar sinkronisasi tidak terhenti.
- Perizinan tabel (`GRANT ALL ... TO authenticated`) pada migrasi database Supabase.
- Layar UI `Lainnya -> Sinkronisasi` (`SyncScreen`) menampilkan status real-time, jumlah antrean pending/gagal, waktu terakhir sinkron, serta tombol "Sinkronkan Sekarang" dan "Coba Lagi".
- Auto-sync berbasis konektivitas jaringan dan trigger event Realtime melalui `RealtimeSyncManager`.
- Penanganan unauthorized (HTTP 401) dan unauthenticated yang aman tanpa kehilangan data antrean lokal.
- Unit test komprehensif untuk LWW conflict resolution, error / unauthorized handling, dan UI state.
- Dokumentasi endpoint di `docs/endpoints/F-10-sync.md` dan pelacakan status di `docs/FEATURES.md`.

## Acceptance Criteria

- [x] Operasi tulis lokal masuk ke Room dan tercatat di tabel `sync_outbox`.
- [x] WorkManager `SyncWorker` berjalan berkala saat terhubung ke jaringan.
- [x] Sinkronisasi dua arah (`syncAll`): push pending outbox lalu pull data remote terbaru.
- [x] Resolusi konflik mengikuti Last-Write-Wins (LWW) berdasar `updated_at`.
- [x] Data terhapus secara soft delete (`deleted_at` / `is_archived`) tersinkron dengan benar.
- [x] Pengguna dapat memantau jumlah antrean perubahan offline dan status sinkronisasi dari UI.
- [x] Pengguna dapat memicu sinkronisasi manual atau mengulang pengiriman antrean gagal via UI.
- [x] Status unauthenticated / HTTP 401 ditangani dengan anggun tanpa merusak database lokal.
- [x] Tidak ada service-role key atau secret Supabase tersimpan di aplikasi Android.
- [x] Seluruh string UI tersedia dalam bahasa Indonesia (`values/`) dan Inggris (`values-en/`).
- [x] Compile, unit test, lint, dan APK debug berhasil (`BUILD SUCCESSFUL`).

## Verification Commands

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

## Current Status

- Implemented & verified.

