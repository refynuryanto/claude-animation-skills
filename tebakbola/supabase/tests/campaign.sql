-- Kampanye hadiah & RPC admin. Dijalankan setelah test.sql di database yang sama.
reset role;
delete from public.users; delete from matches; delete from quizzes;
insert into auth.users (id, email) select ('00000000-0000-0000-0000-00000000000' || g)::uuid, 'p' || g || '@contoh.test'
from generate_series(1, 5) g on conflict (id) do update set email = excluded.email;
insert into matches (id, league_name, home_team, away_team, kickoff_time) values (:m1, 'L', 'H', 'A', now() + interval '1 minute');
insert into quizzes (id, title) values (:qz, 'Q');
insert into quiz_questions (quiz_id, question_text, option_a, option_b, option_c, option_d, correct_option)
select :qz, 'soal ' || g, 'a', 'b', 'c', 'd', 'C' from generate_series(1, 2) g;
insert into private.admins values ('00000000-0000-0000-0000-000000000005');
select private.current_month() as mon \gset

set role authenticated;
select t.login(1); select create_profile('satu'); select t.login(2); select create_profile('dua');
select t.throws('select * from private.campaigns', 'permission denied', 'kampanye tak bisa dibaca langsung');
select t.throws('insert into private.admins values (auth.uid())', 'permission denied', 'tak bisa mengangkat diri jadi admin');
select t.ok(not admin_check(), 'pemain bukan admin');
reset role;
-- Semua fungsi admin (selain admin_check) harus menolak pemain.
create function t.admin_calls() returns setof text language sql as $$
    select format('select public.%I(%s)', p.proname, (select string_agg('null', ',') from generate_series(1, p.pronargs)))
    from pg_proc p where p.pronamespace = 'public'::regnamespace and p.proname like 'admin\_%' and p.proname <> 'admin_check' $$;
create temp table calls as select t.admin_calls() q; grant select on calls to authenticated, anon;
set role authenticated; select t.login(2);
select t.throws(replace(q, '(null', case when q ~ 'dashboard|winners|campaign' then '(''2026-12-01''' else '(null' end), 'ADMIN_ONLY', 'pemain ditolak: ' || q) from calls;
reset role; set role anon;
select t.throws(q, 'permission denied', 'anon ditolak: ' || q) from calls;
reset role; set role authenticated;

select t.login(5);
select t.ok(admin_check(), 'admin dikenali tanpa profil pemain');
select t.throws(format('select admin_save_campaign(%L, %L)', :'mon', '{"prize_title":"Jersey","terms":"pendek","target_activity":3,"min_active_days":1,"min_activity":2,"winner_count":1,"prize_cost_idr":0,"is_published":true}'), 'check', 'terbit wajib punya syarat & ketentuan');
select admin_save_campaign(:'mon', jsonb_build_object('prize_title', 'Jersey', 'terms', repeat('Syarat ', 20), 'target_activity', 3,
    'min_active_days', 1, 'min_activity', 2, 'winner_count', 1, 'prize_cost_idr', 500000, 'is_published', false));
select t.login(1);
select t.ok(get_campaign() is null, 'draf tidak terlihat pemain');
select t.login(5);
select admin_save_campaign(:'mon', (admin_dashboard(:'mon') -> 'campaign') || '{"is_published":true}');

-- Pemain 1: tebakan tepat dengan 2x (iklan). Pemain 2: tebakan tepat + kuis dengan 50:50, lalu ulang.
select t.login(1); select get_matches(); select get_matches(); select save_prediction(:m1, 2, 1);
reset role; insert into ad_rewards (transaction_id, user_id, purpose, target_id) values ('c1', '00000000-0000-0000-0000-000000000001', 'DOUBLE_POINTS', :m1);
set role authenticated; select activate_double_points(:m1);
select t.ok((get_campaign() ->> 'my_active_days')::int = 1, 'hari aktif dihitung sekali per hari');
select t.ok(not (get_campaign() ->> 'unlocked')::boolean and (get_campaign() ->> 'progress')::int = 1, 'masih terkunci');
select t.login(2); select get_matches(); select save_prediction(:m1, 2, 1); select start_quiz(:qz) as s \gset
select next_question(:'s'); select begin_lifeline(:'s');
reset role; insert into ad_rewards (transaction_id, user_id, purpose, target_id) values ('c2', '00000000-0000-0000-0000-000000000002', 'FIFTY_FIFTY', :'s'),
    ('c3', '00000000-0000-0000-0000-000000000002', 'RETRY_QUIZ', :qz);
set role authenticated; select end_lifeline(:'s', true);
select t.answer(:'s', 'C'); select t.answer(:'s', 'A');
reset role;
select t.ok((select (points, base_points) = (10, 0) from points_ledger where source = 'QUIZ'), 'poin soal 50:50 tidak masuk hitungan hadiah');
set role authenticated;
select t.ok((get_campaign() ->> 'unlocked')::boolean, 'terbuka setelah target aktivitas');
select start_quiz(:qz) as s \gset
select t.answer(:'s', 'C'); select t.answer(:'s', 'C');
reset role;
select t.ok((select bool_and(base_points = 0) and count(*) = 2 from points_ledger where source = 'QUIZ'), 'ulang kuis tidak masuk hitungan hadiah');
select t.ok((select sum(activity) from private.month_activity(:'mon')) = 3, 'ulang kuis tidak menambah aktivitas');
update matches set kickoff_time = greatest(now() - interval '1 minute', private.month_start(:'mon')) where id = :m1;
set role authenticated; select t.login(5);
select admin_finish_match(:m1, 2, 1);
select admin_winners(:'mon') as w \gset
select t.ok(jsonb_path_exists(:'w'::jsonb, '$.players[*] ? (@.username == "satu" && @.points == 60 && @.base_points == 30 && @.eligible == false && @.winner == false)'), '2x tidak menaikkan poin hadiah, aktivitas kurang = tidak layak');
select t.ok(jsonb_path_exists(:'w'::jsonb, '$.players[*] ? (@.username == "dua" && @.winner == true && @.email == null)'), 'hak turun ke yang memenuhi syarat; email tertutup sebelum bulan berakhir');
select t.ok((admin_dashboard(:'mon') #>> '{ads,total}')::int = 3, 'iklan terverifikasi dihitung untuk admin');
-- Majukan semuanya satu bulan ke belakang: email pemenang terbuka.
reset role; select (:'mon'::date - interval '1 month')::date as prev \gset
insert into private.campaigns select :'prev', prize_title, prize_image_url, consolation_title, terms, target_activity, 0, 0, winner_count, 0, true, now() from private.campaigns;
update points_ledger set occurred_at = private.month_start(:'prev') + interval '1 day';
set role authenticated;
select t.ok(jsonb_path_exists(admin_winners(:'prev'), '$.players[*] ? (@.winner == true && @.email starts with "p")'), 'email pemenang terbuka setelah bulan berakhir');

-- Kuis & pertandingan
select admin_save_quiz(null, 'Baru', '', true, '[{"question_text":"x","option_a":"1","option_b":"2","option_c":"3","option_d":"4","correct_option":"B","points":10},{"question_text":"y","option_a":"1","option_b":"2","option_c":"3","option_d":"4","correct_option":"A","points":10}]') as nq \gset
select admin_quiz(:'nq') #> '{questions,0}' as q0 \gset
select admin_save_quiz(:'nq', 'Baru 2', 'Umum', false, jsonb_build_array(:'q0'::jsonb || '{"points":20}'));
select t.ok(jsonb_array_length(admin_quiz(:'nq') -> 'questions') = 1 and admin_quiz(:'nq') #>> '{questions,0,id}' = :'q0'::jsonb ->> 'id'
    and (admin_quiz(:'nq') #>> '{questions,0,points}')::int = 20, 'sunting kuis: ID soal tetap, sisanya dihapus');
select t.throws(format('select admin_save_quiz(%L, ''B'', null, true, ''[{"question_text":"x","correct_option":"Z"}]'')', :'nq'), 'INVALID_QUESTION', 'soal tidak lengkap ditolak');
select admin_set_quiz_active(:qz, false);
select t.ok(jsonb_path_exists(admin_quizzes(), '$[*] ? (@.title == "Q" && @.is_active == false && @.players == 1)'), 'daftar kuis admin');
select admin_add_match('L', 'X', 'Y', now() + interval '1 day') as nm \gset
select t.throws(format('select admin_finish_match(%L, 1, 0)', :'nm'), 'NOT_STARTED', 'skor sebelum kickoff ditolak');
select admin_cancel_match(:'nm');
select t.ok(jsonb_path_exists(admin_matches(), '$[*] ? (@.home_team == "X" && @.status == "CANCELLED")'), 'pertandingan dibatalkan');
reset role;
