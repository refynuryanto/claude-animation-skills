-- RPC untuk panel admin (admin-web/). Setiap fungsi menolak siapa pun di luar private.admins.

create function private.is_admin() returns boolean
language sql stable security definer set search_path = '' as $$
    select exists (select 1 from private.admins where user_id = auth.uid())
$$;
create function private.require_admin() returns void
language plpgsql stable security definer set search_path = '' as $$
begin
    if not private.is_admin() then raise exception 'ADMIN_ONLY'; end if;
end $$;

create function public.admin_check() returns boolean
language sql stable security definer set search_path = '' as $$ select private.is_admin() $$;

create function private.valid_month(p_month date) returns date
language plpgsql immutable set search_path = '' as $$
begin
    if p_month is null or extract(day from p_month) <> 1 then raise exception 'INVALID_MONTH'; end if;
    return p_month;
end $$;

-- Dashboard ---------------------------------------------------------------------------
create function public.admin_dashboard(p_month date) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    v_month date := private.valid_month(p_month);
    v_from timestamptz := private.month_start(v_month);
    v_to timestamptz := private.month_start((v_month + interval '1 month')::date);
    v_progress bigint;
begin
    perform private.require_admin();
    v_progress := private.campaign_progress(v_month);
    return jsonb_build_object(
        'progress', v_progress,
        'campaign', (select to_jsonb(c) from private.campaigns c where c.month = v_month),
        'ads', (select jsonb_build_object('total', count(*),
                    'double', count(*) filter (where purpose = 'DOUBLE_POINTS'),
                    'fifty', count(*) filter (where purpose = 'FIFTY_FIFTY'),
                    'retry', count(*) filter (where purpose = 'RETRY_QUIZ'))
                from public.ad_rewards
                where created_at >= v_from and created_at < v_to and transaction_id not like 'dev:%'),
        'ecpm_idr', (select rewarded_ecpm_idr from private.settings),
        'ssv_enabled', (select require_ssv from private.settings),
        'users_total', (select count(*) from public.users),
        'users_today', (select count(*) from private.active_days
                        where day = (now() at time zone 'Asia/Jakarta')::date),
        'users_month', (select count(distinct user_id) from private.active_days
                        where day >= v_month and day < v_month + interval '1 month'));
end $$;

create function public.admin_set_ecpm(p_ecpm_idr numeric) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform private.require_admin();
    if p_ecpm_idr is null or p_ecpm_idr < 0 then raise exception 'INVALID_INPUT'; end if;
    update private.settings set rewarded_ecpm_idr = p_ecpm_idr where singleton;
end $$;

create function public.admin_save_campaign(p_month date, p jsonb) returns void
language plpgsql security definer set search_path = '' as $$
declare v_month date := private.valid_month(p_month);
begin
    perform private.require_admin();
    insert into private.campaigns as c (month, prize_title, prize_image_url, consolation_title, terms,
        target_activity, min_active_days, min_activity, winner_count, prize_cost_idr, is_published)
    values (v_month, trim(p ->> 'prize_title'), nullif(trim(p ->> 'prize_image_url'), ''),
        nullif(trim(p ->> 'consolation_title'), ''), trim(coalesce(p ->> 'terms', '')),
        (p ->> 'target_activity')::int, (p ->> 'min_active_days')::int, (p ->> 'min_activity')::int,
        (p ->> 'winner_count')::int, (p ->> 'prize_cost_idr')::bigint, (p ->> 'is_published')::boolean)
    on conflict (month) do update set prize_title = excluded.prize_title,
        prize_image_url = excluded.prize_image_url, consolation_title = excluded.consolation_title,
        terms = excluded.terms, target_activity = excluded.target_activity,
        min_active_days = excluded.min_active_days, min_activity = excluded.min_activity,
        winner_count = excluded.winner_count, prize_cost_idr = excluded.prize_cost_idr,
        is_published = excluded.is_published;
end $$;

-- Kuis --------------------------------------------------------------------------------
create function public.admin_quizzes() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
    perform private.require_admin();
    return coalesce((select jsonb_agg(jsonb_build_object(
        'id', q.id, 'title', q.title, 'category', q.category, 'is_active', q.is_active,
        'questions', (select count(*) from public.quiz_questions where quiz_id = q.id),
        'players', (select count(*) from public.quiz_attempts where quiz_id = q.id)
    ) order by q.created_at desc, q.title) from public.quizzes q), '[]'::jsonb);
end $$;

create function public.admin_quiz(p_id uuid) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
    perform private.require_admin();
    return (select jsonb_build_object('id', q.id, 'title', q.title, 'category', q.category, 'is_active', q.is_active,
        'questions', coalesce((select jsonb_agg(to_jsonb(x) - 'quiz_id' order by x.question_text)
                               from public.quiz_questions x where x.quiz_id = q.id), '[]'::jsonb))
        from public.quizzes q where q.id = p_id);
end $$;

create function public.admin_set_quiz_active(p_id uuid, p_active boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform private.require_admin();
    update public.quizzes set is_active = p_active where id = p_id;
    if not found then raise exception 'QUIZ_NOT_FOUND'; end if;
end $$;

-- p_id null = kuis baru. Soal yang tidak ada di p_questions dihapus; ID yang tetap dipertahankan.
create function public.admin_save_quiz(p_id uuid, p_title text, p_category text, p_active boolean, p_questions jsonb)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    v_id uuid := p_id;
    v_keep uuid[] := '{}';
    v_q uuid;
    q jsonb;
begin
    perform private.require_admin();
    if coalesce(trim(p_title), '') = '' or jsonb_typeof(p_questions) is distinct from 'array'
       or jsonb_array_length(p_questions) not between 1 and 50 then raise exception 'INVALID_INPUT'; end if;

    if v_id is null then
        insert into public.quizzes (title, category, is_active)
        values (trim(p_title), nullif(trim(p_category), ''), p_active) returning id into v_id;
    else
        update public.quizzes set title = trim(p_title), category = nullif(trim(p_category), ''), is_active = p_active
        where id = v_id;
        if not found then raise exception 'QUIZ_NOT_FOUND'; end if;
    end if;

    for q in select * from jsonb_array_elements(p_questions) loop
        if exists (select 1 from unnest(array['question_text', 'option_a', 'option_b', 'option_c', 'option_d']) k
                   where coalesce(trim(q ->> k), '') = '')
           or coalesce(q ->> 'correct_option', '') not in ('A', 'B', 'C', 'D')
           or coalesce((q ->> 'points')::int, 0) not between 1 and 100 then raise exception 'INVALID_QUESTION'; end if;

        update public.quiz_questions set question_text = trim(q ->> 'question_text'),
            option_a = trim(q ->> 'option_a'), option_b = trim(q ->> 'option_b'),
            option_c = trim(q ->> 'option_c'), option_d = trim(q ->> 'option_d'),
            correct_option = q ->> 'correct_option', points = (q ->> 'points')::int
        where id = (q ->> 'id')::uuid and quiz_id = v_id returning id into v_q;
        if v_q is null then
            insert into public.quiz_questions (quiz_id, question_text, option_a, option_b, option_c, option_d, correct_option, points)
            values (v_id, trim(q ->> 'question_text'), trim(q ->> 'option_a'), trim(q ->> 'option_b'),
                    trim(q ->> 'option_c'), trim(q ->> 'option_d'), q ->> 'correct_option', (q ->> 'points')::int)
            returning id into v_q;
        end if;
        v_keep := v_keep || v_q;
    end loop;
    delete from public.quiz_questions where quiz_id = v_id and id <> all (v_keep);
    return v_id;
end $$;

-- Pertandingan ------------------------------------------------------------------------
create function public.admin_matches() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
    perform private.require_admin();
    return coalesce((select jsonb_agg(jsonb_build_object(
        'id', m.id, 'league_name', m.league_name, 'home_team', m.home_team, 'away_team', m.away_team,
        'kickoff_time', m.kickoff_time, 'status', m.status, 'home_score', m.home_score, 'away_score', m.away_score,
        'from_api', m.external_id is not null, 'is_manual', m.is_manual,
        'predictions', (select count(*) from public.predictions where match_id = m.id)
    ) order by m.kickoff_time desc) from public.matches m
    where m.kickoff_time > now() - interval '14 days'), '[]'::jsonb);
end $$;

create function public.admin_add_match(p_league text, p_home text, p_away text, p_kickoff timestamptz) returns uuid
language plpgsql security definer set search_path = '' as $$
declare v_id uuid;
begin
    perform private.require_admin();
    if coalesce(trim(p_league), '') = '' or coalesce(trim(p_home), '') = '' or coalesce(trim(p_away), '') = ''
       or lower(trim(p_home)) = lower(trim(p_away)) or p_kickoff is null or p_kickoff <= now() then
        raise exception 'INVALID_INPUT';
    end if;
    insert into public.matches (league_name, home_team, away_team, kickoff_time)
    values (trim(p_league), trim(p_home), trim(p_away), p_kickoff) returning id into v_id;
    return v_id;
end $$;

create function public.admin_finish_match(p_id uuid, p_home int, p_away int) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform private.require_admin();
    if p_home is null or p_away is null or p_home not between 0 and 99 or p_away not between 0 and 99 then
        raise exception 'INVALID_SCORE';
    end if;
    perform 1 from public.matches where id = p_id and kickoff_time > now();
    if found then raise exception 'NOT_STARTED'; end if;
    perform private.finish_match(p_id, p_home, p_away);
end $$;

create function public.admin_cancel_match(p_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform private.require_admin();
    update public.matches set status = 'CANCELLED' where id = p_id;
    if not found then raise exception 'MATCH_NOT_FOUND'; end if;
end $$;

-- Pemenang ----------------------------------------------------------------------------
-- Email hanya dibuka untuk pemenang setelah bulannya berakhir, untuk mengirim hadiah.
create function public.admin_winners(p_month date) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    v_month date := private.valid_month(p_month);
    v_ended boolean := now() >= private.month_start((v_month + interval '1 month')::date);
    c private.campaigns;
begin
    perform private.require_admin();
    perform private.campaign_progress(v_month);
    select * into c from private.campaigns where month = v_month;
    return jsonb_build_object(
        'ended', v_ended, 'unlocked', c.unlocked_at is not null, 'has_campaign', c.month is not null,
        'open_matches', (select count(*) from public.matches
            where status in ('UPCOMING', 'LIVE') and kickoff_time >= private.month_start(v_month)
              and kickoff_time < private.month_start((v_month + interval '1 month')::date)),
        'min_active_days', c.min_active_days, 'min_activity', c.min_activity,
        'winner_count', c.winner_count, 'prize_title', c.prize_title, 'consolation_title', c.consolation_title,
        'players', coalesce((select jsonb_agg(jsonb_build_object(
            'rank', r.rank, 'username', u.username, 'points', r.points, 'base_points', r.base_points,
            'active_days', r.active_days, 'activity', r.activity, 'eligible', r.eligible,
            'winner', coalesce(r.prize_position <= c.winner_count, false),
            'email', case when v_ended and r.prize_position <= c.winner_count then a.email end
        ) order by r.rank)
        from private.prize_ranking(v_month) r
        join public.users u on u.id = r.user_id join auth.users a on a.id = r.user_id
        where r.rank <= 50 or r.prize_position <= c.winner_count), '[]'::jsonb));
end $$;

revoke execute on all functions in schema private from public, anon, authenticated;
do $$
declare f regprocedure;
begin
    for f in select p.oid from pg_proc p join pg_namespace n on n.oid = p.pronamespace
             where n.nspname = 'public' and p.proname like 'admin\_%' loop
        execute format('revoke execute on function %s from public, anon, authenticated', f);
        execute format('grant execute on function %s to authenticated', f);
    end loop;
end $$;
