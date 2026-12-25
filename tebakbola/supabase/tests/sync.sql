-- Robot jadwal: memakai helper dari test.sql, database baru.
\set ON_ERROR_STOP on
delete from matches; delete from points_ledger;
insert into auth.users values ('00000000-0000-0000-0000-000000000009');
create function t.fx(id int, kickoff interval, st text, h int default null, a int default null, liga text default 'Liga Inggris')
returns jsonb language sql as $$ select jsonb_build_object('external_id', id, 'league_name', liga, 'home_team', 'H' || id,
    'away_team', 'A' || id, 'kickoff_time', date_trunc('hour', now()) + kickoff, 'status', st, 'home_score', h, 'away_score', a) $$;
grant usage on schema t to service_role;

set role authenticated;
select t.throws('select sync_plan()', 'permission denied', 'pengguna tak bisa memanggil robot');
select t.throws('select sync_apply(null, ''[]'')', 'permission denied', 'pengguna tak bisa mengisi skor');
select t.login(9); select create_profile('robotfan');
reset role; set role service_role;

select t.ok(jsonb_array_length(sync_plan() -> 'days') = 3, 'maksimal 3 tanggal per putaran');
select t.ok((sync_apply(current_date, jsonb_build_array(
    t.fx(1, '2 hours', 'UPCOMING'), t.fx(2, '3 hours', 'UPCOMING'), t.fx(3, '-1 hour', 'FINISHED', 1, 0))) ->> 'inserted')::int = 2,
    'hanya pertandingan mendatang yang ditambahkan');
select t.ok(sync_apply(null, jsonb_build_array(t.fx(1, '2 hours', 'UPCOMING'))) = '{"inserted":0,"updated":0}', 'data sama tidak menulis ulang');
select t.ok(jsonb_array_length(sync_plan() -> 'fixture_ids') = 0, 'belum kickoff: skor tidak dipantau');

reset role; set role authenticated;
select save_prediction((get_matches() #>> '{matches,0,id}')::uuid, 2, 1);
select save_prediction((get_matches() #>> '{matches,1,id}')::uuid, 2, 1);
reset role; update predictions set is_double_points = true where match_id = (select id from matches where external_id = 2);
select set_config('app.sync', 'on', false);
update matches set kickoff_time = now() - interval '110 minutes' where external_id = 1;
select set_config('app.sync', '', false);

set role service_role;
select t.ok(sync_plan() -> 'fixture_ids' = '[1]', 'pertandingan berjalan dipantau');
select t.ok(sync_plan() -> 'fixture_ids' = '[]', 'tidak dipantau dua kali dalam jeda yang sama');
select sync_apply(null, jsonb_build_array(t.fx(1, '-110 minutes', 'LIVE', 2, 1)));
reset role; select t.ok((select count(*) from points_ledger) = 0, 'skor sementara tidak memberi poin');
set role service_role; select sync_apply(null, jsonb_build_array(t.fx(1, '-110 minutes', 'FINISHED', 2, 1)));
reset role; select t.ok((select sum(points) from points_ledger) = 30, 'skor akhir dari API langsung memberi poin');
select t.ok(not (select is_manual from matches where external_id = 1), 'tulisan robot bukan suntingan manual');

update matches set home_score = 3 where external_id = 1;
select t.ok((select is_manual from matches where external_id = 1), 'koreksi admin mengunci baris');
set role service_role; select sync_apply(null, jsonb_build_array(t.fx(1, '-110 minutes', 'FINISHED', 2, 1)));
reset role; select t.ok((select home_score from matches where external_id = 1) = 3 and (select sum(points) from points_ledger) = 10, 'robot tidak menimpa koreksi admin');

set role authenticated;
select t.ok(not (get_matches() #>> '{matches,0,double_available}')::boolean, 'jatah 2x terpakai');
reset role; set role service_role; select sync_apply(null, jsonb_build_array(t.fx(2, '3 hours', 'CANCELLED')));
reset role; select t.ok(not private.double_used('00000000-0000-0000-0000-000000000009', now() + interval '3 hours'), 'batal mengembalikan jatah 2x');
set role authenticated;
select t.throws(format('select save_prediction(%L,1,1)', (select m ->> 'id' from jsonb_array_elements(get_matches() -> 'matches') m where m ->> 'status' = 'CANCELLED')), 'MATCH_LOCKED', 'pertandingan batal terkunci');
reset role; set role service_role; select sync_apply(null, jsonb_build_array(t.fx(2, '2 days', 'UPCOMING')));
reset role; select t.ok((select status from matches where external_id = 2) = 'UPCOMING', 'jadwal ulang membuka kembali');

-- Semua tanggal terisi setelah beberapa putaran, lalu berhenti; kuota dihormati.
delete from private.sync_days;
do $$ declare d jsonb; begin
    for i in 1..3 loop for d in select jsonb_array_elements(public.sync_plan() -> 'days') loop
        perform public.sync_apply((d #>> '{}')::date, '[]', case when i = 3 then 'ditolak paket' end); end loop; end loop;
end $$;
select t.ok((select count(*) from private.sync_days) = 9, '9 tanggal tercakup dalam 3 putaran');
select t.ok(sync_plan() -> 'days' = '[]', 'tanggal yang gagal tidak diulang terus');
delete from private.sync_days; update private.sync_usage set requests = 94;
select t.ok(jsonb_array_length(sync_plan() -> 'days') = 1 and sync_plan() -> 'days' = '[]', 'berhenti di 95% kuota');

update private.sync_usage set requests = 0; update private.settings set days_ahead = 1;
select t.ok(jsonb_array_length(sync_plan() -> 'days') = 3, 'paket gratis: kemarin s.d. besok');
do $$ begin for i in -1..1 loop perform public.sync_apply((now() at time zone 'utc')::date + i, '[]'); end loop; end $$;
select t.ok(sync_plan() -> 'days' = '[]', 'paket gratis: tanggal lain tidak diminta');

select sync_apply(null, jsonb_build_array(t.fx(50, '5 hours', 'UPCOMING'), t.fx(51, '5 hours', 'UPCOMING') || '{"home_logo_url":"https://x/1.png"}'));
select sync_apply(null, jsonb_build_array(t.fx(50, '5 hours', 'UPCOMING') || '{"away_logo_url":"https://x/2.png"}', t.fx(51, '5 hours', 'UPCOMING')));
select t.ok((select away_logo_url from matches where external_id = 50) = 'https://x/2.png', 'laga lama mendapat logo');
select t.ok((select home_logo_url from matches where external_id = 51) = 'https://x/1.png', 'logo tidak hilang bila API tak mengirimnya');
