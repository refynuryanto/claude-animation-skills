# SLW Skor

Aplikasi Android kuis dan tebak skor sepak bola. Kotlin + Jetpack Compose, backend Supabase, iklan AdMob.
Folder ini berdiri sendiri dan tidak terkait dengan starter kit Remotion di root repo.

```
android/    aplikasi: domain/ (model, kontrak) · data/ (Supabase) · ads/ · push/ · ui/ (layar + ViewModel)
supabase/   migrations/ (skema, RPC, RLS) · functions/admob-ssv (verifikasi iklan) · tests/ · seed.sql
```

## Mode demo

`cd android && ./gradlew assembleDemo` menghasilkan APK "SLW Skor Demo" dengan data contoh di memori: tanpa
Supabase, tanpa login, iklan uji Google. Bisa terpasang berdampingan dengan aplikasi utama.

## Menjalankan

1. **Supabase**: buat proyek khusus pengembangan, lalu dari folder `tebakbola/`:
   ```
   supabase link --project-ref <ref>
   supabase db push
   ```
   Jalankan isi `supabase/seed.sql` di SQL Editor untuk data contoh. Seed mematikan verifikasi iklan
   (`require_ssv = false`), jadi **jangan** dijalankan di proyek produksi.
2. **Google Sign-In**: di Google Cloud Console buat dua OAuth client ID, yaitu *Web application* dan *Android*
   (package `com.slwskor.app` + SHA-1 keystore). Di Supabase > Authentication > Google, aktifkan provider dan
   isi client ID + secret dari yang *Web*.
3. **Aplikasi**: salin `android/local.properties.example` ke `android/local.properties`, isi, lalu buka folder
   `android/` di Android Studio atau jalankan `./gradlew installDebug`.
4. **Notifikasi (opsional)**: taruh `google-services.json` di `android/app/`. Tanpa berkas itu aplikasi tetap jalan.
   Kirim notifikasi dari Firebase Console.

## Mengelola konten (Supabase Dashboard)

| Tugas | Cara |
|---|---|
| Tambah pertandingan | Otomatis (lihat di bawah), atau baris baru di `matches`. Tampil jika kickoff dalam 14 hari ke depan |
| Input skor akhir | Otomatis, atau isi `home_score`, `away_score`, dan `status = FINISHED`, atau `select private.finish_match('<id>', 2, 1);` |
| Koreksi skor | Ubah skornya; poin semua pengguna dihitung ulang otomatis |
| Tambah kuis | `quizzes` dengan `is_active = false`, isi `quiz_questions`, baru aktifkan |
| Hadiah bulanan | `monthly_prizes`, kolom `month` = tanggal 1 |
| Produk | Panel admin, menu **Toko** (tabel `affiliate_products`) |

## Jadwal dan skor otomatis (API-Football)

Function `sync-matches` berjalan tiap 5 menit: mengambil jadwal kemarin s.d. 7 hari ke depan, memantau skor
pertandingan yang sedang berjalan, dan menyimpan skor akhir. Poin lalu dihitung trigger database.

1. Buat akun di api-football.com dan salin kunci API-nya.
2. Dari folder `tebakbola/`:
   ```
   supabase db push
   supabase functions deploy sync-matches
   supabase secrets set API_FOOTBALL_KEY=...
   ```
3. Isi alamat proyek di `supabase/setup/cron.sql`, lalu jalankan di SQL Editor. Kata sandi antara cron dan function
   dibuat otomatis dan disimpan di Vault.
4. Tunggu 1 menit, lalu jalankan `supabase/setup/cek.sql` untuk melihat laporannya.
   **Wajib untuk Liga 1**: pastikan ID di `private.sync_sources` (274) memang kasta tertinggi Indonesia pada musim
   berjalan, dan tim senior putra memang bernama `Indonesia`. Perbaiki tabel itu bila berbeda.

Tanpa CLI: `setup/bundle.sh` membuat satu berkas per function untuk ditempel di Edge Functions > Via Editor.
Matikan "Verify JWT" di pengaturan function tersebut.

| Kebutuhan | Cara |
|---|---|
| Tambah/matikan liga | Tabel `private.sync_sources` (`is_active`) |
| Klasemen Liga 1 | Otomatis bila paket API membukanya (`sync_plan().standings`). Bila ditolak, isi sekali di panel menu **Liga 1**; hasil berikutnya ditambahkan sendiri. Pasang function `sync-matches` **sebelum** migrasi `20261226000003_league.sql` |
| Isi otomatis produk | Function `product-info` (Verify JWT mati). Untuk Shopee perlu Secrets `SHOPEE_APP_ID` dan `SHOPEE_APP_SECRET` dari Open API Shopee Affiliate; tanpa itu hanya nama yang mungkin terbaca |
| Soal otomatis | Function `generate-quiz` (Verify JWT mati). Secret `GEMINI_API_KEY` (aistudio.google.com, paket gratis) atau `ANTHROPIC_API_KEY` (platform.claude.com, berbayar); bila keduanya ada, Gemini yang dipakai. Secret opsional `GEMINI_MODEL` dan `ANTHROPIC_MODEL` mengganti modelnya. Hasil mengisi formulir kuis dan baru tersimpan setelah admin menekan Simpan |
| Ganti paket API | Gratis (hanya kemarin s.d. besok, skor diambil per tanggal karena `ids` ditolak): `update private.settings set daily_quota = 100, days_ahead = 1;` Berbayar: `daily_quota = 7500, days_ahead = 7`. Mulai kuota 1000, skor dipantau lebih rapat |
| Lihat kegagalan | Jalankan `setup/cek.sql`, dan lihat log function |
| Pakai kembali robot setelah koreksi manual | `update matches set is_manual = false where id = '...';` |

Yang dipakai adalah skor 90 menit: gol perpanjangan waktu dan adu penalti tidak dihitung. Tulis ini di syarat &
ketentuan. Menyunting skor, status, atau jam kickoff sendiri otomatis mengunci baris itu dari robot. Pertandingan
yang ditunda atau batal tidak memberi poin dan mengembalikan jatah 2x. Logo klub diambil dari
API-Football atas pilihan pengelola. Logo adalah merek dagang klub dan bisa memicu pengaduan di Google Play. Untuk
mematikannya, kosongkan `home_logo_url` dan `away_logo_url` di `fixtures.ts` dan tabel `matches`; aplikasi kembali
menampilkan perisai berinisial.

## Yang sengaja berbeda dari PRD

- **Poin disimpan di `points_ledger`**, bukan kolom `monthly_points`/`total_points`. Reset bulanan cukup filter
  tanggal (WIB) tanpa cron, dan klasemen mingguan jadi mungkin. Poin tebakan masuk ke bulan kickoff.
- **Klien tidak bisa membaca `quiz_questions`** atau menulis tabel apa pun. Kunci jawaban, timer 15 detik, waktu
  kickoff, dan perhitungan poin seluruhnya di server.
- **Reward iklan diverifikasi server** (AdMob SSV), supaya 2x poin tidak bisa diklaim tanpa menonton.

Aturan yang tidak disebut di PRD dan saya tetapkan: bonus cepat +5 poin; mengulang kuis hanya menambah selisih
terhadap skor terbaik; 2x poin berlaku untuk satu pertandingan per minggu; 50:50 sekali per permainan dan
menghapus bonus cepat di soal itu; poin seri diurutkan dari yang lebih dulu mencapainya.

## Sebelum rilis

1. Proyek Supabase produksi: `supabase db push` lalu `supabase functions deploy admob-ssv`, **tanpa** seed.
2. Di AdMob, isi callback SSV unit *Rewarded* dengan `https://<ref>.supabase.co/functions/v1/admob-ssv`.
   Nama reward harus satu kata tanpa spasi, misalnya `reward`.
3. Isi ID AdMob di `local.properties`. Build release menolak jalan bila ada yang kosong.
4. Ganti `applicationId`, nama, dan ikon sesuai brand; siapkan keystore.
5. Halaman kebijakan privasi dan hapus akun ada di `web/` (tempel di tampilan HTML Blogger). Isi tautannya di Play Console.
6. Periksa aturan hadiah: kebijakan promosi/kontes Google Play, kebijakan iklan rewarded AdMob (iklan di sini
   menambah poin yang menentukan hadiah fisik), dan izin undian/promosi berhadiah di Indonesia.

## Test

```
supabase/tests/run.sh                        # SQL, butuh PostgreSQL 15+ lokal
node --test supabase/tests/*.test.ts         # Node 22.18+
cd android && ./gradlew testDebugUnitTest lintDebug
```

## Panel admin di hosting sendiri

`.github/workflows/panel-ftp.yml` membangun dan mengunggah `admin-web` lewat FTPS setiap kali foldernya berubah di branch
kerja. Isi Secrets GitHub: `FTP_HOST`, `FTP_USER`, `FTP_PASSWORD`, `FTP_DIR`. Panel harus berada di akar domain atau
subdomain (bukan subfolder) dan memakai HTTPS. Pengunggah tidak pernah menghapus berkas, dan menolak folder yang sudah
berisi situs lain (penandanya `slw-panel.txt`).
