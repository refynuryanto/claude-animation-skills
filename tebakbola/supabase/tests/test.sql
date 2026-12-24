\set ON_ERROR_STOP on
create schema t;
grant usage on schema t to authenticated, anon;
create function t.ok(p boolean, m text) returns void language plpgsql as
$$ begin if p is not true then raise exception 'GAGAL: %', m; end if; raise notice 'ok - %', m; end $$;
create function t.throws(q text, code text, m text) returns void language plpgsql as $$
begin
    begin execute q; exception when others then
        perform t.ok(sqlerrm like '%' || code || '%', m || ' [' || sqlerrm || ']'); return;
    end;
    raise exception 'GAGAL: % (tidak ada error)', m;
end $$;
create function t.login(n int) returns void language sql as
$$ select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000' || n, false) $$;
-- Baca kunci jawaban sebagai superuser, khusus test.
create function t.right(s uuid) returns text language sql security definer as
$$ select q.correct_option from public.quiz_sessions x
   join public.quiz_questions q on q.id = x.question_ids[x.current_index + 1] where x.id = s $$;
create function t.wrong(s uuid) returns text language sql as
$$ select case t.right(s) when 'A' then 'B' else 'A' end $$;
create function t.age(s uuid, secs int) returns void language sql security definer as
$$ update public.quiz_sessions set served_at = served_at - make_interval(secs => secs),
   paused_at = paused_at - make_interval(secs => secs) where id = s $$;
create function t.answer(s uuid, o text) returns jsonb language sql as
$$ select public.answer_question(s, (public.next_question(s) -> 'question' ->> 'id')::uuid, o) $$;

insert into auth.users select ('00000000-0000-0000-0000-00000000000' || g)::uuid from generate_series(1, 4) g;
insert into matches (id, league_name, home_team, away_team, kickoff_time) values
    ('10000000-0000-0000-0000-000000000001', 'L', 'H1', 'A1', now() + interval '1 hour'),
    ('10000000-0000-0000-0000-000000000002', 'L', 'H2', 'A2', now() + interval '1 hour'),
    ('10000000-0000-0000-0000-000000000003', 'L', 'H3', 'A3', now() - interval '1 second');
insert into quizzes (id, title) values ('20000000-0000-0000-0000-000000000001', 'Q');
insert into quiz_questions (quiz_id, question_text, option_a, option_b, option_c, option_d, correct_option)
select '20000000-0000-0000-0000-000000000001', 'soal ' || g, 'a', 'b', 'c', 'd', 'C' from generate_series(1, 3) g;
\set m1 '\'10000000-0000-0000-0000-000000000001\''
\set m2 '\'10000000-0000-0000-0000-000000000002\''
\set m3 '\'10000000-0000-0000-0000-000000000003\''
\set qz '\'20000000-0000-0000-0000-000000000001\''

set role authenticated;
-- Profil
select t.login(1);
select t.ok(get_my_profile() is null, 'pengguna baru belum punya profil');
select t.throws('select get_matches()', 'PROFILE_REQUIRED', 'RPC butuh profil');
select t.throws($$select create_profile('a b')$$, 'INVALID_USERNAME', 'username tidak valid');
select create_profile('Budi', 'Persija');
select t.login(2);
select t.throws($$select create_profile('bUDI')$$, 'USERNAME_TAKEN', 'username unik tanpa beda huruf besar');
select create_profile('siti'); select t.login(3); select create_profile('joko');

-- Akses langsung ditolak
select t.throws('select * from quiz_questions', 'permission denied', 'soal tak bisa dibaca langsung');
select t.throws('select * from users', 'permission denied', 'tabel users tertutup');
select t.throws('insert into points_ledger(user_id,points,source,ref_id,occurred_at) values (auth.uid(),999,''QUIZ'',auth.uid(),now())', 'permission denied', 'tak bisa menulis poin');
select t.throws('update predictions set points_earned=99', 'permission denied', 'tak bisa menulis tebakan langsung');
select t.throws('select record_ad_reward(''x'', auth.uid(), ''RETRY_QUIZ'', auth.uid())', 'permission denied', 'tak bisa membuat reward');
select t.throws('select private.finish_match(null,1,1)', 'permission denied', 'fungsi admin tertutup');
reset role; set role anon;
select t.throws('select public.get_matches()', 'permission denied', 'anon ditolak');
reset role; set role authenticated;

-- Tebakan
select t.login(1);
select t.throws('select save_prediction(''10000000-0000-0000-0000-000000000003'',1,0)', 'MATCH_LOCKED', 'terkunci setelah kickoff');
select t.throws('select save_prediction(''10000000-0000-0000-0000-000000000001'',21,0)', 'INVALID_SCORE', 'skor di luar batas');
select t.throws('select activate_double_points(''10000000-0000-0000-0000-000000000001'')', 'PREDICTION_REQUIRED', '2x butuh tebakan');
select save_prediction(:m1, 0, 0); select save_prediction(:m1, 2, 1); select save_prediction(:m2, 1, 0);
select t.throws('select activate_double_points(''10000000-0000-0000-0000-000000000001'')', 'REWARD_PENDING', '2x butuh iklan terverifikasi');
reset role; set role service_role;
select record_ad_reward('tx1', '00000000-0000-0000-0000-000000000001', 'DOUBLE_POINTS', :m1);
select record_ad_reward('tx1', '00000000-0000-0000-0000-000000000001', 'DOUBLE_POINTS', :m1);
select record_ad_reward('tx2', '00000000-0000-0000-0000-000000000001', 'DOUBLE_POINTS', :m2);
reset role;
select t.ok((select count(*) from ad_rewards) = 2, 'callback ganda diabaikan');
set role authenticated;
select activate_double_points(:m1);
select t.throws('select activate_double_points(''10000000-0000-0000-0000-000000000002'')', 'DOUBLE_ALREADY_USED', '2x sekali per minggu');
select save_prediction(:m1, 2, 1);
select t.ok(jsonb_path_exists(get_matches(), '$.matches[*].prediction ? (@.is_double_points == true && @.home == 2)'), 'daftar pertandingan memuat tebakan');
select t.login(2); select save_prediction(:m1, 3, 0);
select t.login(3); select save_prediction(:m1, 1, 1);
reset role;
select private.finish_match(:m1, 2, 1);
select t.ok((select array_agg(points_earned order by predicted_home desc) from predictions where match_id = :m1) = '{10,60,0}', 'poin 10 / 30x2 / 0');
select private.finish_match(:m1, 1, 1);
select t.ok((select sum(points) from points_ledger) = 30 and (select count(*) from points_ledger) = 1, 'koreksi skor dihitung ulang tanpa dobel');
update matches set status = 'LIVE' where id = :m1;
select t.ok((select count(*) from points_ledger) = 0, 'batal selesai menghapus poin');
select private.finish_match(:m1, 2, 1);
select t.throws('update matches set status=''FINISHED'' where id=''10000000-0000-0000-0000-000000000002''', 'finished_needs_score', 'FINISHED wajib ada skor');
select t.ok(private.score_prediction(0,0,2,2,false)=10 and private.score_prediction(0,1,3,1,false)=0, 'seri & salah');
select t.ok(private.period_start('month','2026-12-31 18:00+00') = '2026-12-31 17:00+00', 'bulan mengikuti WIB');

-- Kuis
set role authenticated; select t.login(1);
select start_quiz(:qz) as s \gset
select t.ok(start_quiz(:qz) = :'s', 'sesi aktif dilanjutkan');
select t.ok(next_question(:'s')::text not like '%correct_option%', 'kunci jawaban tidak dikirim');
select t.ok((t.answer(:'s', t.right(:'s')) ->> 'points')::int = 15, 'benar + bonus cepat');
select next_question(:'s'); select t.age(:'s', 8);
select t.ok((t.answer(:'s', t.right(:'s')) ->> 'points')::int = 10, 'benar tanpa bonus');
select next_question(:'s') #>> '{question,id}' as q \gset
select t.age(:'s', 20);
select t.ok((answer_question(:'s', :'q', t.right(:'s')) ->> 'correct') = 'false', 'lewat 15 detik = salah');
select t.throws(format('select answer_question(%L,%L,''C'')', :'s', :'q'), 'QUESTION_MISMATCH', 'jawaban ulang ditolak');
select t.ok((next_question(:'s') #>> '{result,points_awarded}')::int = 25, 'hasil akhir 25');
select t.throws('select start_quiz(''20000000-0000-0000-0000-000000000001'')', 'REWARD_PENDING', 'ulang kuis butuh iklan');
select t.login(2);
select t.throws(format('select next_question(%L)', :'s'), 'SESSION_NOT_FOUND', 'sesi orang lain tertutup');
reset role; select record_ad_reward('tx3', '00000000-0000-0000-0000-000000000001', 'RETRY_QUIZ', :qz);
set role authenticated; select t.login(1);
select start_quiz(:qz) as s \gset
select next_question(:'s'); select begin_lifeline(:'s'); select t.age(:'s', 40);
select t.throws(format('select end_lifeline(%L,true)', :'s'), 'REWARD_PENDING', '50:50 butuh iklan');
reset role; select record_ad_reward('tx4', '00000000-0000-0000-0000-000000000001', 'FIFTY_FIFTY', :'s');
set role authenticated;
select end_lifeline(:'s', true) as v \gset
select t.ok(jsonb_array_length(:'v'::jsonb #> '{question,eliminated}') = 2 and not (:'v'::jsonb #> '{question,eliminated}') ? 'C', '50:50 membuang dua jawaban salah');
select t.ok((:'v'::jsonb #>> '{question,remaining_ms}')::int > 0, 'timer berhenti selama iklan');
select t.throws(format('select begin_lifeline(%L)', :'s'), 'LIFELINE_UNAVAILABLE', '50:50 sekali per sesi');
select t.ok((t.answer(:'s', 'C') ->> 'points')::int = 10, 'tanpa bonus cepat setelah 50:50');
select t.answer(:'s', t.right(:'s')); select t.answer(:'s', t.right(:'s'));
select t.ok((next_question(:'s') #>> '{result,points_awarded}')::int = 15, 'ulang hanya menambah selisih (40-25)');
select t.ok((get_quizzes() #>> '{0,best_score}')::int = 40, 'skor terbaik tercatat');
-- Aplikasi ditutup di tengah soal
select t.login(3); select start_quiz(:qz) as s \gset
select next_question(:'s'); select t.age(:'s', 60);
select t.ok((next_question(:'s') ->> 'index')::int = 1, 'soal kedaluwarsa dilewati saat lanjut');

-- Klasemen & profil (kickoff m1 bisa jatuh di minggu/bulan lain, samakan dulu)
reset role; update matches set kickoff_time = now() where id = :m1;
set role authenticated; select t.login(1);
select t.ok((get_my_profile() ->> 'monthly_points')::int = 100 and (get_my_profile() ->> 'rank')::int = 1, 'profil: 60 + 40 poin, peringkat 1');
select t.ok(jsonb_array_length(get_leaderboard('month') -> 'entries') = 2, 'klasemen bulanan');
select t.ok((get_leaderboard('week') #>> '{me,points}')::int = 100, 'klasemen mingguan');
select t.ok(jsonb_array_length(get_my_history()) = 2, 'riwayat');
reset role; update points_ledger set occurred_at = occurred_at - interval '40 days';
set role authenticated;
select t.ok((get_my_profile() ->> 'monthly_points')::int = 0 and (get_my_profile() ->> 'total_points')::int = 100, 'ganti bulan: bulanan 0, total tetap');
select delete_my_account();
reset role;
select t.ok(not exists (select 1 from predictions where user_id = '00000000-0000-0000-0000-000000000001')
        and not exists (select 1 from points_ledger where user_id = '00000000-0000-0000-0000-000000000001'), 'hapus akun membersihkan data');
\i :seed
select t.login(2);
select t.ok(jsonb_array_length(get_quizzes()) = 2, 'seed valid');
