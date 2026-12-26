-- Tab Liga 1. Memakai helper dari test.sql dan t.fx dari sync.sql.
reset role; delete from matches; delete from points_ledger; update private.settings set days_ahead = 7;
update private.settings set daily_quota = 100; update private.sync_usage set requests = 0; update private.league_info set checked_at = null;
create function t.l1(id int, kickoff interval, st text, home text, away text, h int default null, a int default null) returns jsonb
language sql as $$ select t.fx(id, kickoff, st, h, a, 'Liga 1 Indonesia') || jsonb_build_object('home_team', home, 'away_team', away) $$;
create function t.started(p_id int, ago interval, polled interval) returns void language plpgsql as $$ begin
    perform set_config('app.sync', 'on', true);
    update matches set kickoff_time = now() - ago, polled_at = now() - polled where external_id = p_id;
    perform set_config('app.sync', '', true); end $$;

set role authenticated; select t.login(9);
select t.throws('select sync_standings(''[]'')', 'permission denied', 'pemain tak bisa mengisi klasemen');
select t.throws('select * from private.league_table', 'permission denied', 'tabel mentah tertutup');
select t.throws('select admin_league()', 'ADMIN_ONLY', 'pemain tak bisa membuka klasemen admin');
select t.throws('select admin_save_league(''[]'')', 'ADMIN_ONLY', 'pemain tak bisa menyimpan klasemen');
select t.ok(get_league() -> 'standings' = '[]' and get_league() -> 'matches' = '[]', 'kosong sebelum ada data');
reset role; set role anon; select t.throws('select get_league()', 'permission denied', 'anon ditolak');
reset role;

select t.ok((sync_plan() -> 'standings' ->> 'league_id')::int = 274, 'klasemen diminta pertama kali');
select t.ok(sync_plan() -> 'standings' = 'null', 'tidak diminta dua kali');
select sync_standings('[]', 'Free plans do not have access to this season');
select sync_apply(null, jsonb_build_array(t.l1(100, '1 hour', 'UPCOMING', 'Persija', 'Persib'),
    t.l1(101, '2 hours', 'UPCOMING', 'Arema', 'Persija'), t.fx(102, '1 hour', 'UPCOMING')));

-- Liga 1 dipantau tiap ~10 menit, liga lain tetap ~30 menit, dan melambat bila kuota menipis.
select t.started(102, '30 minutes', '10 minutes');
select t.ok(sync_plan() -> 'fixture_ids' = '[]', 'liga lain belum waktunya');
select t.started(100, '30 minutes', '10 minutes');
update private.sync_usage set requests = 70;
select t.ok(sync_plan() -> 'fixture_ids' = '[]', 'kuota menipis: Liga 1 ikut jarang');
update private.sync_usage set requests = 0;
select t.ok(jsonb_array_length(sync_plan() -> 'fixture_ids') = 2, 'Liga 1 dipantau tiap 10 menit');

select sync_apply(null, jsonb_build_array(t.l1(100, '-30 minutes', 'LIVE', 'Persija', 'Persib', 1, 0)));
set role authenticated;
select t.ok(get_league() #>> '{matches,0,status}' = 'LIVE' and (get_league() #>> '{matches,0,home_score}')::int = 1
    and jsonb_array_length(get_league() -> 'matches') = 2 and get_league() ->> 'scores_at' is not null, 'skor berjalan tampil, hanya Liga 1');

-- Tabel manual, lalu hasil berikutnya masuk sendiri dan ikut bila dikoreksi.
select t.login(5);
select t.ok(admin_league() -> 'unknown' = '["Arema", "Persib", "Persija"]', 'nama tim robot ditampilkan');
select t.throws('select admin_save_league(''[{"team":"A"},{"team":" a "}]'')', 'INVALID_INPUT', 'nama ganda ditolak');
select admin_save_league('[{"team":"Persija","win":5,"draw":1,"loss":1,"goals_for":12,"goals_against":5},
    {"team":"persib","win":5,"draw":2,"loss":0,"goals_for":11,"goals_against":3,"adjustment":-3}]');
select t.ok(admin_league() -> 'unknown' = '["Arema"]', 'huruf besar kecil tidak masalah');
select t.login(9);
select t.ok(get_league() #>> '{standings,0,team}' = 'Persija' and (get_league() #>> '{standings,1,points}')::int = 14
    and not (get_league() ->> 'official')::boolean, 'urutan dan sanksi poin');
reset role; select sync_apply(null, jsonb_build_array(t.l1(100, '-2 hours', 'FINISHED', 'Persija', 'Persib', 0, 2)));
select t.ok((select (points, played, goals_for, goals_against, "position") from private.league_standings() where team = 'persib') = (17, 8, 13, 3, 1::bigint), 'hasil baru ditambahkan');
select t.ok((select (points, loss) from private.league_standings() where team = 'Persija') = (16, 2), 'yang kalah juga dihitung');
update matches set home_score = 2 where external_id = 100;
select t.ok((select points from private.league_standings() where team = 'persib') = 15, 'koreksi skor mengubah klasemen');
set role authenticated; select t.login(5);
select admin_save_league((select jsonb_agg(r) from jsonb_array_elements(admin_league() -> 'standings') r));
reset role; select t.ok((select points from private.league_standings() where team = 'persib') = 15, 'simpan ulang tidak menghitung dua kali');

-- Bila API membuka klasemen, tabelnya menggantikan yang manual dan memakai urutan resmi.
select t.ok(sync_plan() -> 'standings' = 'null', 'klasemen yang ditolak menunggu 24 jam');
update private.league_info set checked_at = now() - interval '25 hours';
select t.ok(sync_plan() -> 'standings' <> 'null', 'dicoba lagi setelah 24 jam');
select sync_standings('[{"rank":2,"team":"Persija","win":6,"draw":0,"loss":0,"goals_for":9,"goals_against":0,"points":18},
    {"rank":1,"team":"Persib","logo_url":"https://x/p.png","win":6,"draw":0,"loss":0,"goals_for":7,"goals_against":1,"points":18}]');
select t.ok((select array_agg(team order by "position") from private.league_standings()) = '{Persib,Persija}'
    and (select sum(played) from private.league_standings()) = 12, 'urutan resmi, tanpa tambahan sendiri');
update private.league_info set checked_at = now() - interval '2 hours'; select t.started(100, '200 minutes', '0');
select t.ok(sync_plan() -> 'standings' <> 'null', 'diperbarui setelah pertandingan selesai');
select t.ok(sync_plan() -> 'standings' = 'null', 'cukup sekali');
select sync_standings('[]', 'gagal'); select t.ok((select count(*) from private.league_table) = 2, 'gagal tidak menghapus tabel');

-- Paket gratis: skor diminta per tanggal, bukan per ID.
update private.settings set days_ahead = 1; update private.sync_usage set requests = 0; update private.league_info set checked_at = now();
delete from private.sync_days; insert into private.sync_days select (now() at time zone 'utc')::date + i, now() from generate_series(-1, 1) i;
delete from matches;
select sync_apply(null, jsonb_build_array(t.l1(200, '1 hour', 'UPCOMING', 'Persija', 'Persib'), t.fx(201, '1 hour', 'UPCOMING'), t.fx(202, '1 hour', 'UPCOMING')));
select t.ok(sync_plan() -> 'days' = '[]', 'gratis: belum kickoff, tidak ada permintaan');
select t.started(200, '1 minute', '10 minutes'); select t.started(201, '1 minute', '10 minutes');
select t.started(202, '60 hours', '10 hours');
create table t.plan as select sync_plan() p;
select t.ok((select p -> 'fixture_ids' = '[]' and p -> 'days' = to_jsonb(array[((now() - interval '1 minute') at time zone 'utc')::date]) from t.plan), 'gratis: skor diminta lewat tanggalnya');
select t.ok((select requests from private.sync_usage where day = (now() at time zone 'utc')::date) = 1, 'gratis: satu permintaan untuk semua laga hari itu');
select t.ok(sync_plan() -> 'days' = '[]', 'gratis: menunggu jeda berikutnya');
select sync_apply((now() at time zone 'utc')::date, jsonb_build_array(t.l1(200, '-1 hour', 'LIVE', 'Persija', 'Persib', 1, 0)));
select t.ok((select home_score from matches where external_id = 200) = 1, 'gratis: skor berjalan masuk');
