-- Setelah setup/cron.sql: kata sandi, panggilan robot, dan data untuk laporan setup/cek.sql.
select t.ok((select count(*) from net.sent where url = 'https://GANTI_REF.supabase.co/functions/v1/sync-matches?mode=check') = 1, 'cron.sql memanggil function');
set role authenticated;
select t.throws('select check_sync_secret(''x'')', 'permission denied', 'pengguna tak bisa menebak kata sandi robot');
reset role;
create table t.secret as select headers ->> 'x-sync-secret' as s from net.sent; grant select on t.secret to service_role;
set role service_role;
select t.ok(check_sync_secret((select s from t.secret)) and length((select s from t.secret)) = 72, 'kata sandi cron diterima');
select t.ok(not check_sync_secret('salah') and check_sync_secret(null) is false, 'kata sandi salah ditolak');
reset role;
insert into net._http_response (status_code, content) values (200,
    '{"indonesian_leagues":[{"id":274,"name":"Liga 1","current":{"year":2026,"end":"2027-05-30"}}],"national_teams":[{"id":1,"name":"Indonesia"}]}'),
    (null, null);
