-- Logika profil, tebak skor, dan klasemen. Pesan exception = kode error untuk klien.

create function private.current_player() returns uuid
language plpgsql stable security definer set search_path = '' as $$
declare v_id uuid;
begin
    select id into v_id from public.users where id = auth.uid();
    if v_id is null then raise exception 'PROFILE_REQUIRED'; end if;
    return v_id;
end $$;

-- Awal bulan/minggu dalam WIB.
create function private.period_start(p_period text, p_at timestamptz) returns timestamptz
language sql stable set search_path = '' as $$
    select date_trunc(p_period, p_at at time zone 'Asia/Jakarta') at time zone 'Asia/Jakarta'
$$;

create function private.consume_reward(p_user uuid, p_purpose text, p_target uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    if (select require_ssv from private.settings) then
        update public.ad_rewards set consumed_at = now()
        where id = (
            select id from public.ad_rewards
            where user_id = p_user and purpose = p_purpose and target_id = p_target
              and consumed_at is null
            order by id limit 1 for update skip locked
        );
        if not found then raise exception 'REWARD_PENDING'; end if;
    else
        insert into public.ad_rewards (transaction_id, user_id, purpose, target_id, consumed_at)
        values ('dev:' || gen_random_uuid(), p_user, p_purpose, p_target, now());
    end if;
end $$;

-- Tebak skor ------------------------------------------------------------------
create function private.score_prediction(
    p_ph int, p_pa int, p_h int, p_a int, p_double boolean
) returns int language sql immutable set search_path = '' as $$
    select case
        when p_ph = p_h and p_pa = p_a then 30
        when sign(p_ph - p_pa) = sign(p_h - p_a) then 10
        else 0
    end * case when p_double then 2 else 1 end
$$;

-- Jalan otomatis saat skor akhir diinput, termasuk bila admin mengoreksinya.
-- Poin dicatat pada tanggal kickoff supaya input telat tidak bocor ke bulan berikutnya.
create function private.on_match_changed() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
    delete from public.points_ledger
    where source = 'PREDICTION'
      and ref_id in (select id from public.predictions where match_id = new.id);

    if new.status = 'FINISHED' then
        update public.predictions
        set is_calculated = true,
            points_earned = private.score_prediction(
                predicted_home, predicted_away, new.home_score, new.away_score, is_double_points)
        where match_id = new.id;

        insert into public.points_ledger (user_id, points, source, ref_id, occurred_at)
        select user_id, points_earned, 'PREDICTION', id, new.kickoff_time
        from public.predictions where match_id = new.id and points_earned > 0;
    else
        update public.predictions set is_calculated = false, points_earned = 0
        where match_id = new.id and is_calculated;
    end if;
    return null;
end $$;

create trigger matches_score_predictions
    after update of home_score, away_score, status, kickoff_time on public.matches
    for each row when (old.* is distinct from new.*)
    execute function private.on_match_changed();

-- Untuk admin di SQL Editor: select private.finish_match('<id>', 2, 1);
create function private.finish_match(p_match_id uuid, p_home int, p_away int) returns void
language plpgsql set search_path = '' as $$
begin
    update public.matches set home_score = p_home, away_score = p_away, status = 'FINISHED'
    where id = p_match_id;
    if not found then raise exception 'MATCH_NOT_FOUND'; end if;
end $$;

create function public.save_prediction(p_match_id uuid, p_home int, p_away int) returns void
language plpgsql security definer set search_path = '' as $$
declare v_user uuid := private.current_player();
begin
    -- "for share" membuat input skor admin menunggu, sehingga tak ada tebakan yang terlewat hitung.
    perform 1 from public.matches
    where id = p_match_id and status = 'UPCOMING' and clock_timestamp() < kickoff_time for share;
    if not found then raise exception 'MATCH_LOCKED'; end if;
    if p_home is null or p_away is null or p_home not between 0 and 20 or p_away not between 0 and 20 then
        raise exception 'INVALID_SCORE';
    end if;

    insert into public.predictions (user_id, match_id, predicted_home, predicted_away)
    values (v_user, p_match_id, p_home, p_away)
    on conflict (user_id, match_id) do update
    set predicted_home = excluded.predicted_home, predicted_away = excluded.predicted_away;
end $$;

-- Apakah jatah 2x (satu pertandingan per minggu kickoff) sudah terpakai?
create function private.double_used(p_user uuid, p_kickoff timestamptz) returns boolean
language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.predictions p join public.matches m on m.id = p.match_id
        where p.user_id = p_user and p.is_double_points
          and private.period_start('week', m.kickoff_time) = private.period_start('week', p_kickoff)
    )
$$;

create function public.activate_double_points(p_match_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare
    v_user uuid := private.current_player();
    v_kickoff timestamptz;
begin
    perform 1 from public.users where id = v_user for update;   -- serialkan per pengguna
    select kickoff_time into v_kickoff from public.matches
    where id = p_match_id and status = 'UPCOMING' and clock_timestamp() < kickoff_time for share;
    if not found then raise exception 'MATCH_LOCKED'; end if;
    perform 1 from public.predictions where user_id = v_user and match_id = p_match_id;
    if not found then raise exception 'PREDICTION_REQUIRED'; end if;
    if private.double_used(v_user, v_kickoff) then raise exception 'DOUBLE_ALREADY_USED'; end if;

    perform private.consume_reward(v_user, 'DOUBLE_POINTS', p_match_id);
    update public.predictions set is_double_points = true
    where user_id = v_user and match_id = p_match_id;
end $$;

create function public.get_matches() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare v_user uuid := private.current_player();
begin
    return jsonb_build_object(
        'server_time', now(),
        'matches', coalesce((
            select jsonb_agg(jsonb_build_object(
                'id', m.id, 'league_name', m.league_name,
                'home_team', m.home_team, 'home_logo_url', m.home_logo_url,
                'away_team', m.away_team, 'away_logo_url', m.away_logo_url,
                'kickoff_time', m.kickoff_time, 'status', m.status,
                'home_score', m.home_score, 'away_score', m.away_score,
                'double_available', not private.double_used(v_user, m.kickoff_time),
                'prediction', case when p.id is null then null else jsonb_build_object(
                    'home', p.predicted_home, 'away', p.predicted_away,
                    'is_double_points', p.is_double_points, 'is_calculated', p.is_calculated,
                    'points_earned', p.points_earned) end
            ) order by (m.status = 'FINISHED'), m.kickoff_time)
            from public.matches m
            left join public.predictions p on p.match_id = m.id and p.user_id = v_user
            where m.kickoff_time between now() - interval '3 days' and now() + interval '14 days'
        ), '[]'::jsonb));
end $$;

-- Klasemen --------------------------------------------------------------------
-- Seri dipecah oleh siapa yang lebih dulu mencapai poinnya.
create function private.ranking(p_from timestamptz, p_to timestamptz)
returns table (user_id uuid, points bigint, rank bigint)
language sql stable security definer set search_path = '' as $$
    select user_id, sum(points),
           row_number() over (order by sum(points) desc, max(occurred_at), user_id)
    from public.points_ledger
    where occurred_at >= p_from and occurred_at < p_to
    group by user_id
$$;

create function public.get_leaderboard(p_period text) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
    v_user uuid := private.current_player();
    v_from timestamptz;
    v_to timestamptz;
begin
    if p_period is null or p_period not in ('month', 'week') then raise exception 'INVALID_PERIOD'; end if;
    v_from := private.period_start(p_period, now());
    v_to := private.period_start(p_period, v_from + case p_period when 'month' then interval '32 days' else interval '8 days' end);
    return (
        with r as materialized (
            select k.rank, k.points, k.user_id, u.username
            from private.ranking(v_from, v_to) k join public.users u on u.id = k.user_id
        )
        select jsonb_build_object(
            'server_time', now(),
            'period_end', v_to,
            'entries', coalesce((
                select jsonb_agg(jsonb_build_object('rank', rank, 'username', username,
                    'points', points, 'is_me', user_id = v_user) order by rank)
                from r where rank <= 50), '[]'::jsonb),
            'me', (select jsonb_build_object('rank', rank, 'username', username,
                    'points', points, 'is_me', true) from r where user_id = v_user)));
end $$;

-- Profil ----------------------------------------------------------------------
create function public.create_profile(p_username text, p_favorite_team text default null) returns void
language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then raise exception 'AUTH_REQUIRED'; end if;
    if p_username is null or p_username !~ '^[A-Za-z0-9_]{3,20}$' then raise exception 'INVALID_USERNAME'; end if;
    if exists (select 1 from public.users where id = auth.uid()) then raise exception 'PROFILE_EXISTS'; end if;
    insert into public.users (id, username, favorite_team, avatar_url)
    select id, p_username, nullif(trim(left(p_favorite_team, 50)), ''), raw_user_meta_data ->> 'avatar_url'
    from auth.users where id = auth.uid();
exception when unique_violation then raise exception 'USERNAME_TAKEN';
end $$;

-- Mengembalikan null bila pengguna belum memilih username.
create function public.get_my_profile() returns jsonb
language sql stable security definer set search_path = '' as $$
    select jsonb_build_object(
        'username', u.username, 'avatar_url', u.avatar_url, 'favorite_team', u.favorite_team,
        'monthly_points', coalesce(k.points, 0), 'rank', k.rank,
        'total_points', (select coalesce(sum(points), 0) from public.points_ledger where user_id = u.id),
        'predictions_scored', s.scored, 'predictions_correct', s.correct)
    from public.users u
    left join private.ranking(private.period_start('month', now()), 'infinity') k on k.user_id = u.id
    cross join lateral (
        select count(*) as scored, count(*) filter (where points_earned > 0) as correct
        from public.predictions where user_id = u.id and is_calculated
    ) s
    where u.id = auth.uid()
$$;

create function public.get_my_history() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare v_user uuid := private.current_player();
begin
    return coalesce((
        select jsonb_agg(to_jsonb(h) order by h.at desc) from (
            select * from (
                select 'PREDICTION' as type, m.home_team || ' vs ' || m.away_team as title,
                       format('Tebakan %s-%s, hasil %s-%s', p.predicted_home, p.predicted_away,
                              m.home_score, m.away_score) as detail,
                       p.points_earned as points, m.kickoff_time as at
                from public.predictions p join public.matches m on m.id = p.match_id
                where p.user_id = v_user and p.is_calculated
                union all
                select 'QUIZ', q.title, format('Dimainkan %s kali', a.attempt_count),
                       a.score_earned, a.updated_at
                from public.quiz_attempts a join public.quizzes q on q.id = a.quiz_id
                where a.user_id = v_user
            ) x order by x.at desc limit 50
        ) h), '[]'::jsonb);
end $$;

create function public.set_fcm_token(p_token text) returns void
language sql security definer set search_path = '' as $$
    update public.users set fcm_token = p_token where id = auth.uid()
$$;

-- Google Play mewajibkan penghapusan akun dari dalam aplikasi.
create function public.delete_my_account() returns void
language sql security definer set search_path = '' as $$
    delete from auth.users where id = auth.uid()
$$;

-- Dipanggil Edge Function admob-ssv setelah tanda tangan Google terverifikasi.
create function public.record_ad_reward(
    p_transaction_id text, p_user_id uuid, p_purpose text, p_target_id uuid
) returns void language sql security definer set search_path = '' as $$
    insert into public.ad_rewards (transaction_id, user_id, purpose, target_id)
    select p_transaction_id, id, p_purpose, p_target_id from public.users where id = p_user_id
    on conflict (transaction_id) do nothing
$$;
