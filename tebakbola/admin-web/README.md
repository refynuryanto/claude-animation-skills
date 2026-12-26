# Panel admin SLW Skor

Next.js statis (`output: "export"`), login Google lewat Supabase. Salin `.env.example` ke `.env.local`, lalu `npm install && npm run build`; unggah isi `out/`.

Tidak ada kunci rahasia di sini. Setiap RPC `admin_*` memeriksa `private.admins` di database; penjaga di `components/shell.tsx` hanya untuk tampilan. Admin ditambahkan lewat `supabase/setup/jadikan-admin.sql`.
