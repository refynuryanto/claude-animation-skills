-- Kuis: server memegang soal, kunci jawaban, dan timer. Klien hanya menerima satu soal tiap kali.

-- Batas 15 detik + toleransi jaringan 2 detik; bonus cepat < 5 detik + toleransi 1 detik.
create function private.quiz_rules(out limit_s numeric, out grace_s numeric,
                                   out fast_s numeric, out fast_bonus int)
language sql immutable set search_path = '' as $$ select 15, 2, 6, 5 $$;

create function private.lock_session(p_session_id uuid) returns public.quiz_sessions
language plpgsql security definer set search_path = '' as $$
declare s public.quiz_sessions;
begin
    select * into s from public.quiz_sessions
    where id = p_session_id and user_id = private.current_player() for update;
    if not found then raise exception 'SESSION_NOT_FOUND'; end if;
    return s;
end $$;

-- Majukan waktu mulai sebesar lama iklan (maks. 3 menit).
create function private.unpause(s public.quiz_sessions) returns public.quiz_sessions
language plpgsql set search_path = '' as $$
begin
    if s.paused_at is not null then
        s.served_at := s.served_at + least(clock_timestamp() - s.paused_at, interval '3 minutes');
        s.paused_at := null;
    end if;
    return s;
end $$;

-- Catat hasil satu soal, lalu tutup sesi bila itu soal terakhir.
create function private.advance(s public.quiz_sessions, p_points int) returns public.quiz_sessions
language plpgsql security definer set search_path = '' as $$
declare v_best int;
begin
    s.score := s.score + p_points;
    s.correct_count := s.correct_count + (p_points > 0)::int;
    s.current_index := s.current_index + 1;
    s.served_at := null;
    s.paused_at := null;
    s.eliminated := '{}';

    if s.current_index >= cardinality(s.question_ids) then
        s.status := 'FINISHED';
        select score_earned into v_best from public.quiz_attempts
        where user_id = s.user_id and quiz_id = s.quiz_id for update;

        -- Mengulang kuis hanya menambah selisih terhadap skor terbaik.
        s.points_awarded := greatest(s.score - coalesce(v_best, 0), 0);
        insert into public.quiz_attempts as a (user_id, quiz_id, score_earned)
        values (s.user_id, s.quiz_id, s.score)
        on conflict (user_id, quiz_id) do update
        set score_earned = greatest(a.score_earned, excluded.score_earned),
            attempt_count = a.attempt_count + 1, updated_at = now();
        if s.points_awarded > 0 then
            insert into public.points_ledger (user_id, points, source, ref_id, occurred_at)
            values (s.user_id, s.points_awarded, 'QUIZ', s.id, now());
        end if;
    end if;
    return s;
end $$;

create function private.store(s public.quiz_sessions) returns void
language sql security definer set search_path = '' as $$
    update public.quiz_sessions set
        current_index = s.current_index, served_at = s.served_at, paused_at = s.paused_at,
        lifeline_index = s.lifeline_index, eliminated = s.eliminated, score = s.score,
        correct_count = s.correct_count, points_awarded = s.points_awarded, status = s.status
    where id = s.id
$$;

-- Keadaan sesi untuk klien: soal saat ini (tanpa kunci jawaban) atau hasil akhir.
create function private.session_view(s public.quiz_sessions) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
    q public.quiz_questions;
    v_limit numeric := (select limit_s from private.quiz_rules());
begin
    if s.status = 'ACTIVE' then
        select * into q from public.quiz_questions where id = s.question_ids[s.current_index + 1];
    end if;
    return jsonb_build_object(
        'session_id', s.id, 'index', s.current_index, 'total', cardinality(s.question_ids),
        'score', s.score,
        'question', case when q.id is null then null else jsonb_build_object(
            'id', q.id, 'text', q.question_text,
            'options', jsonb_build_object('A', q.option_a, 'B', q.option_b, 'C', q.option_c, 'D', q.option_d),
            'eliminated', to_jsonb(s.eliminated),
            'remaining_ms', greatest(0, round((v_limit
                - extract(epoch from clock_timestamp() - s.served_at)) * 1000))::int,
            'lifeline_available', s.lifeline_index is null) end,
        'result', case when s.status = 'FINISHED' then jsonb_build_object(
            'score', s.score, 'correct_count', s.correct_count, 'total', cardinality(s.question_ids),
            'points_awarded', s.points_awarded,
            'best_score', (select score_earned from public.quiz_attempts
                           where user_id = s.user_id and quiz_id = s.quiz_id)) end);
end $$;

create function public.get_quizzes() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare v_user uuid := private.current_player();
begin
    return coalesce((
        select jsonb_agg(jsonb_build_object(
            'id', q.id, 'title', q.title, 'category', q.category, 'question_count', n.n,
            'best_score', a.score_earned,
            'in_progress', exists (select 1 from public.quiz_sessions s
                where s.quiz_id = q.id and s.user_id = v_user and s.status = 'ACTIVE')
        ) order by q.created_at desc)
        from public.quizzes q
        cross join lateral (select count(*) n from public.quiz_questions where quiz_id = q.id) n
        left join public.quiz_attempts a on a.quiz_id = q.id and a.user_id = v_user
        where q.is_active and n.n > 0), '[]'::jsonb);
end $$;

-- Mulai atau lanjutkan. Percobaan kedua dan seterusnya memakan satu reward iklan.
create function public.start_quiz(p_quiz_id uuid) returns uuid
language plpgsql security definer set search_path = '' as $$
declare
    v_user uuid := private.current_player();
    v_session uuid;
    v_questions uuid[];
begin
    perform 1 from public.users where id = v_user for update;
    select id into v_session from public.quiz_sessions
    where user_id = v_user and quiz_id = p_quiz_id and status = 'ACTIVE';
    if found then return v_session; end if;

    select array_agg(qq.id order by random()) into v_questions
    from public.quiz_questions qq join public.quizzes q on q.id = qq.quiz_id
    where q.id = p_quiz_id and q.is_active;
    if v_questions is null then raise exception 'QUIZ_NOT_FOUND'; end if;

    if exists (select 1 from public.quiz_attempts where user_id = v_user and quiz_id = p_quiz_id) then
        perform private.consume_reward(v_user, 'RETRY_QUIZ', p_quiz_id);
    end if;
    insert into public.quiz_sessions (user_id, quiz_id, question_ids)
    values (v_user, p_quiz_id, v_questions) returning id into v_session;
    return v_session;
end $$;

-- Kirim soal berikutnya. Aman dipanggil ulang: timer soal yang sudah terkirim tetap berjalan.
create function public.next_question(p_session_id uuid) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    s public.quiz_sessions := private.lock_session(p_session_id);
    r record;
begin
    select * into r from private.quiz_rules();
    s := private.unpause(s);
    while s.status = 'ACTIVE' loop
        if s.served_at is not null
           and extract(epoch from clock_timestamp() - s.served_at) > r.limit_s + r.grace_s then
            s := private.advance(s, 0);                         -- waktu habis saat aplikasi ditutup
        elsif not exists (select 1 from public.quiz_questions
                          where id = s.question_ids[s.current_index + 1]) then
            s := private.advance(s, 0);                         -- soal dihapus admin
        else
            s.served_at := coalesce(s.served_at, clock_timestamp());
            exit;
        end if;
    end loop;
    perform private.store(s);
    return private.session_view(s);
end $$;

-- p_option null = waktu habis.
create function public.answer_question(p_session_id uuid, p_question_id uuid, p_option text)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    s public.quiz_sessions := private.lock_session(p_session_id);
    q public.quiz_questions;
    r record;
    v_elapsed numeric;
    v_correct boolean;
    v_bonus int := 0;
begin
    if s.status <> 'ACTIVE' or s.served_at is null
       or s.question_ids[s.current_index + 1] is distinct from p_question_id then
        raise exception 'QUESTION_MISMATCH';                    -- klien memuat ulang via next_question
    end if;
    select * into r from private.quiz_rules();
    select * into q from public.quiz_questions where id = p_question_id;
    s := private.unpause(s);
    v_elapsed := extract(epoch from clock_timestamp() - s.served_at);
    v_correct := coalesce(p_option = q.correct_option, false) and v_elapsed <= r.limit_s + r.grace_s;
    if v_correct and v_elapsed < r.fast_s and s.lifeline_index is distinct from s.current_index then
        v_bonus := r.fast_bonus;
    end if;

    s := private.advance(s, case when v_correct then q.points + v_bonus else 0 end);
    perform private.store(s);
    return jsonb_build_object(
        'correct', v_correct, 'bonus', v_bonus,
        'points', case when v_correct then q.points + v_bonus else 0 end,
        'finished', s.status = 'FINISHED');
end $$;

-- 50:50, sekali per sesi. begin menghentikan timer sebelum iklan; end menjalankannya lagi.
create function public.begin_lifeline(p_session_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare s public.quiz_sessions := private.lock_session(p_session_id);
begin
    if s.status <> 'ACTIVE' or s.served_at is null or s.lifeline_index is not null
       or extract(epoch from clock_timestamp() - s.served_at)
          > (select limit_s + grace_s from private.quiz_rules()) then
        raise exception 'LIFELINE_UNAVAILABLE';
    end if;
    s.paused_at := clock_timestamp();
    s.lifeline_index := s.current_index;
    perform private.store(s);
end $$;

-- p_rewarded false = iklan ditutup sebelum selesai: timer lanjut tanpa bantuan.
create function public.end_lifeline(p_session_id uuid, p_rewarded boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    s public.quiz_sessions := private.lock_session(p_session_id);
    v_correct text;
begin
    if s.paused_at is null then raise exception 'LIFELINE_UNAVAILABLE'; end if;
    if p_rewarded then
        perform private.consume_reward(s.user_id, 'FIFTY_FIFTY', s.id);
        select correct_option into v_correct from public.quiz_questions
        where id = s.question_ids[s.current_index + 1];
        s.eliminated := array(select o from unnest(array['A', 'B', 'C', 'D']) o
                              where o <> v_correct order by random() limit 2);
    end if;
    s := private.unpause(s);
    perform private.store(s);
    return private.session_view(s);
end $$;

-- Hak eksekusi ------------------------------------------------------------------
revoke execute on all functions in schema private from public, anon, authenticated;
revoke execute on all functions in schema public from public, anon, authenticated;
grant execute on function
    public.save_prediction(uuid, int, int), public.activate_double_points(uuid),
    public.get_matches(), public.get_leaderboard(text), public.create_profile(text, text),
    public.get_my_profile(), public.get_my_history(), public.set_fcm_token(text),
    public.delete_my_account(), public.get_quizzes(), public.start_quiz(uuid),
    public.next_question(uuid), public.answer_question(uuid, uuid, text),
    public.begin_lifeline(uuid), public.end_lifeline(uuid, boolean)
    to authenticated;
grant execute on function public.record_ad_reward(text, uuid, text, uuid) to service_role;
