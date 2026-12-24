# TebakBola

Aplikasi Android kuis dan tebak skor sepak bola. Kotlin + Jetpack Compose, backend Supabase, iklan AdMob.
Folder ini berdiri sendiri dan tidak terkait dengan starter kit Remotion di root repo.

```
android/    aplikasi: domain/ (model, kontrak) · data/ (Supabase) · ads/ · push/ · ui/ (layar + ViewModel)
supabase/   migrations/ (skema, RPC, RLS) · functions/admob-ssv (verifikasi iklan) · tests/ · seed.sql
```

## Mode demo

`cd android && ./gradlew assembleDemo` menghasilkan APK "TebakBola Demo" dengan data contoh di memori: tanpa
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
   (package `com.tebakbola.app` + SHA-1 keystore). Di Supabase > Authentication > Google, aktifkan provider dan
   isi client ID + secret dari yang *Web*.
3. **Aplikasi**: salin `android/local.properties.example` ke `android/local.properties`, isi, lalu buka folder
   `android/` di Android Studio atau jalankan `./gradlew installDebug`.
4. **Notifikasi (opsional)**: taruh `google-services.json` di `android/app/`. Tanpa berkas itu aplikasi tetap jalan.
   Kirim notifikasi dari Firebase Console.

## Mengelola konten (Supabase Dashboard)

| Tugas | Cara |
|---|---|
| Tambah pertandingan | Baris baru di `matches`. Tampil jika kickoff dalam 14 hari ke depan |
| Input skor akhir | Isi `home_score`, `away_score`, dan `status = FINISHED`, atau `select private.finish_match('<id>', 2, 1);` |
| Koreksi skor | Ubah skornya; poin semua pengguna dihitung ulang otomatis |
| Tambah kuis | `quizzes` dengan `is_active = false`, isi `quiz_questions`, baru aktifkan |
| Hadiah bulanan | `monthly_prizes`, kolom `month` = tanggal 1 |
| Produk | `affiliate_products` |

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
5. Siapkan kebijakan privasi dan halaman web permintaan hapus akun, keduanya diminta Google Play.
6. Periksa aturan hadiah: kebijakan promosi/kontes Google Play, kebijakan iklan rewarded AdMob (iklan di sini
   menambah poin yang menentukan hadiah fisik), dan izin undian/promosi berhadiah di Indonesia.

## Test

```
supabase/tests/run.sh                        # SQL, butuh PostgreSQL 15+ lokal
node --test supabase/tests/ssv.test.ts       # Node 22.18+
cd android && ./gradlew testDebugUnitTest lintDebug
```
