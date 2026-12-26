-- Ganti email di bawah dengan Gmail Anda. Akun itu harus sudah pernah masuk ke aplikasi atau panel admin.
insert into private.admins (user_id)
select id from auth.users where lower(email) = lower(trim('GANTI_DENGAN_GMAIL_ANDA'))
on conflict do nothing;
select case when count(*) = 0 then 'BELUM ADA ADMIN: periksa ejaan emailnya' else 'BERHASIL, admin: ' || string_agg(u.email, ', ') end as hasil
from private.admins a join auth.users u on u.id = a.user_id;
