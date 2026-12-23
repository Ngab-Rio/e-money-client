# GitHub Pull Request Draft — F-10 Sinkronisasi

## Branch

- Base: `main`
- Head: `feature/f10-sync`

## Title

feat(sync): complete offline-first sync with outbox push, remote pull, LWW conflict resolution, and sync UI

## Description

Melengkapi implementasi fitur F-10 Sinkronisasi secara penuh sesuai PRD dan spesifikasi arsitektur offline-first. Mendukung push mutasi lokal via Room outbox table, pull perubahan remote dari Supabase REST API untuk tabel inti (`wallets`, `categories`, `transactions`, `budgets`), resolusi konflik Last-Write-Wins (LWW) berdasarkan `updated_at`, trigger sinkronisasi otomatis saat online, penanganan otorisasi yang aman, serta layar antarmuka pengguna untuk memantau status sinkronisasi, antrean perubahan, dan pemicu sinkronisasi manual.

## What Changed

- Menambah Room migration 5 -> 6 untuk tabel `sync_outbox` dan entitas `SyncOutboxEntity` beserta `SyncOutboxDao`.
- Menghubungkan mutasi `WalletRepositoryImpl`, `CategoryRepositoryImpl`, `TransactionRepositoryImpl`, dan `BudgetRepositoryImpl` ke `OutboxWriter`.
- Menambah metode `upsert` dan `getById` pada DAO tabel inti (`WalletDao`, `CategoryDao`, `TransactionDao`, `BudgetDao`).
- Mengimplementasikan `SupabaseSyncRepository.pullRemote()` untuk tabel inti dengan resolusi konflik Last-Write-Wins (LWW) berdasarkan `updated_at` dan penanganan soft delete (`deleted_at`).
- Mengimplementasikan `SupabaseSyncRepository.syncAll()` yang menjalankan siklus lengkap push outbox dilanjutkan dengan pull remote.
- Memetakan ID kategori bawaan lokal non-UUID dan semua referensi category/parent ke UUID deterministik per owner sebelum push; default categories dipush parent-first dan dimapping kembali saat pull.
- Mengurutkan outbox parent categories sebelum subcategories serta mengirim semua categories sebelum transactions/budgets untuk mencegah HTTP 409 foreign-key pada `categories.parent_id`.
- Menghidrasi setiap upsert menjadi snapshot penuh dari Room dan memvalidasi kolom wajib, mencegah update wallet/category/budget parsial gagal insert fallback karena kolom `NOT NULL`.
- Memverifikasi dan meng-upsert parent category secara rekursif sebelum child category, termasuk retry dari outbox lama; parent UUID yang tidak ditemukan kini menghasilkan error diagnostik.
- Menambah penanganan status unauthorized (HTTP 401) dengan auto-refresh token via `refreshSession()` dan penanganan unauthenticated yang aman tanpa menghapus antrean offline lokal.
- Menambah migrasi `20261123060000_grant_authenticated_permissions.sql` untuk memberikan hak akses tabel publik ke role `authenticated` di Supabase.
- Menambah deep link email confirmation (`emoney://auth/confirm` dan `/callback`) serta memperbaiki display pesan error autentikasi yang deskriptif pada `AuthScreen`.
- Menambah `SyncPreferences` dan `SyncModule` untuk menyimpan timestamp `last_synced_at`, status sinkronisasi, dan pesan error secara reaktif.
- Menambah `RealtimeSyncManager` untuk auto-sync saat jaringan tersedia dan trigger event Realtime tanpa menulis langsung ke UI.
- Mengonfigurasi `SyncWorker` dengan network constraint dan backoff eksponensial di `MoneyApp`.
- Menambah layar UI `SyncScreen` dan `SyncViewModel` di `Lainnya -> Sinkronisasi` (`Routes.SYNC`) dengan indikator jumlah antrean tertunda/gagal, waktu terakhir sinkron, tombol "Sinkronkan Sekarang", dan "Coba Lagi Perubahan Gagal".
- Melengkapi resource string multi-bahasa (`values/strings.xml` dan `values-en/strings.xml`).
- Menambah unit test untuk resolusi konflik LWW (`ConflictResolutionTest`), skenario repository unauthenticated & outbox recovery (`SupabaseSyncRepositoryTest`), serta state UI (`SyncViewModelTest`).
- Memperbarui dokumentasi endpoint di `docs/endpoints/F-10-sync.md` dan `docs/FEATURES.md`.

## Verification

- [x] `./gradlew :app:compileDebugKotlin`
- [x] `./gradlew :app:testDebugUnitTest`
- [x] `./gradlew :app:lintDebug`
- [x] `./gradlew :app:assembleDebug`

Hasil verifikasi: `BUILD SUCCESSFUL`, seluruh gate hijau tanpa error.

## Manual Test

1. Jalankan aplikasi dan buka menu `Lainnya`.
2. Pastikan terdapat menu `Sinkronisasi` dengan deskripsi antrean offline.
3. Ketuk menu `Sinkronisasi` untuk membuka `SyncScreen`.
4. Periksa kartu status menampilkan "Semua data lokal telah selaras dengan server" atau status antrean saat ini.
5. Buat transaksi atau dompet baru dalam mode offline / pesawat; periksa jumlah perubahan menunggu terkirim bertambah di antrean `SyncScreen`.
6. Aktifkan koneksi jaringan; periksa sinkronisasi terpicu secara otomatis atau ketuk tombol "Sinkronkan Sekarang".
7. Periksa status berubah menjadi "Sedang menyinkronkan…" dan kembali menjadi "Semua data tersinkron" setelah berhasil, dengan pembaruan waktu "Terakhir disinkronkan".
8. Jika ada perubahan yang gagal, pastikan tombol "Coba Lagi Perubahan Gagal" muncul dan dapat ditekan.

## Issue

Closes: `#<nomor-issue>`

## Risk / Remaining Work

- Tabel join / dompet bersama (P-12) akan menggunakan policy keanggotaan tambahan pada milestone terkait.
- Bucket attachment foto (receipts) untuk transaksi akan dihubungkan saat fitur lampiran/OCR dikerjakan.

## Security

- Menggunakan anon key runtime dan Authorization Bearer token; tidak ada service-role key atau rahasia server dalam bundle aplikasi Android.
- RLS tetap ditegakkan di seluruh tabel Supabase.
- Penanganan 401 Unauthorized aman dan tidak menghilangkan data outbox yang belum disinkronkan.

