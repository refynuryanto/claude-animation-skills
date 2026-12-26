-- Hadiah bulanan yang terbuka dari aktivitas pemain. Iklan sengaja TIDAK memengaruhi syarat maupun
-- peringkat hadiah: kebijakan AdMob melarang barang fisik sebagai imbalan menonton iklan.

-- Admin panel. Tabel di skema private, jadi pemain tidak bisa mengangkat dirinya sendiri.
create table private.admins (
    user_id uuid primary key references auth.users(id) on delete cascade,
    created_at timestamptz not null default now()
);

create table private.active_days (
    user_id uuid not null references public.users(id) on delete cascade,
    day date not null,                                  -- tanggal WIB
    primary key (user_id, day)
);
create index active_days_day_idx on private.active_days (day);

create table private.campaigns (
    month date primary key check (extract(day from month) = 1),
    prize_title text not null check (char_length(trim(prize_title)) between 3 and 80),
    prize_image_url text check (prize_image_url like 'https://%'),
    consolation_title text,                             -- hadiah bila target tidak tercapai
    terms text not null default '',
    target_activity int not null check (target_activity > 0),   -- tebakan + kuis semua pemain
    min_active_days int not null check (min_active_days between 0 and 28),
    min_activity int not null check (min_activity >= 0),        -- tebakan + kuis per pemain
    winner_count int not null default 1 check (winner_count between 1 and 10),
    prize_cost_idr bigint not null default 0 check (prize_cost_idr >= 0),   -- hanya untuk admin
    is_published boolean not null default false,
    unlocked_at timestamptz,                            -- sekali terbuka, tetap terbuka
    check (not is_published or char_length(terms) >= 100)
);

alter table private.settings add column rewarded_ecpm_idr numeric not null default 0 check (rewarded_ecpm_idr >= 0);

-- Poin tanpa bantuan iklan ------------------------------------------------------
alter table public.points_ledger add column base_points int not null default 0;
alter table public.quiz_sessions
    add column ad_points int not null default 0,        -- poin dari soal yang memakai 50:50
    add column is_retry boolean not null default false,
    add column finished_at timestamptz;

update public.quiz_sessions s set finished_at = s.created_at,
    is_retry = exists (select 1 from public.quiz_sessions o where o.user_id = s.user_id and o.quiz_id = s.quiz_id
                       and o.status = 'FINISHED' and o.created_at < s.created_at)
where s.status = 'FINISHED';
update public.points_ledger l set base_points = case when p.is_double_points then l.points / 2 else l.points end
from public.predictions p where l.source = 'PREDICTION' and p.id = l.ref_id;
update public.points_ledger l set base_points = l.points
from public.quiz_sessions s where l.source = 'QUIZ' and s.id = l.ref_id and not s.is_retry;

alter table public.points_ledger add constraint base_points_range check (base_points between 0 and points);
create index quiz_sessions_finished_idx on public.quiz_sessions (finished_at) where status = 'FINISHED' and not is_retry;

create or replace function private.on_match_changed() returns trigger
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

        insert into public.points_ledger (user_id, points, base_points, source, ref_id, occurred_at)
        select user_id, points_earned, private.score_prediction(
                   predicted_home, predicted_away, new.home_score, new.away_score, false),
               'PREDICTION', id, new.kickoff_time
        from public.predictions where match_id = new.id and points_earned > 0;
    else
        update public.predictions set is_calculated = false, points_earned = 0
        where match_id = new.id and is_calculated;
    end if;
    return null;
end $$;

create or replace function private.advance(s public.quiz_sessions, p_points int) returns public.quiz_sessions
language plpgsql security definer set search_path = '' as $$
declare v_best int;
begin
    if cardinality(s.eliminated) > 0 then s.ad_points := s.ad_points + p_points; end if;
    s.score := s.score + p_points;
    s.correct_count := s.correct_count + (p_points > 0)::int;
    s.current_index := s.current_index + 1;
    s.served_at := null;
    s.paused_at := null;
    s.eliminated := '{}';

    if s.current_index >= cardinality(s.question_ids) then
        s.status := 'FINISHED';
        s.finished_at := now();
        select score_earned into v_best from public.quiz_attempts
        where user_id = s.user_id and quiz_id = s.quiz_id for update;
        s.is_retry := v_best is not null;

        -- Mengulang kuis hanya menambah selisih terhadap skor terbaik.
        s.points_awarded := greatest(s.score - coalesce(v_best, 0), 0);
        insert into public.quiz_attempts as a (user_id, quiz_id, score_earned)
        values (s.user_id, s.quiz_id, s.score)
        on conflict (user_id, quiz_id) do update
        set score_earned = greatest(a.score_earned, excluded.score_earned),
            attempt_count = a.attempt_count + 1, updated_at = now();
        if s.points_awarded > 0 then
            insert into public.points_ledger (user_id, points, base_points, source, ref_id, occurred_at)
            values (s.user_id, s.points_awarded,
                    case when s.is_retry then 0 else s.score - s.ad_points end, 'QUIZ', s.id, now());
        end if;
    end if;
    return s;
end $$;

create or replace function private.store(s public.quiz_sessions) returns void
language sql security definer set search_path = '' as $$
    update public.quiz_sessions set
        current_index = s.current_index, served_at = s.served_at, paused_at = s.paused_at,
        lifeline_index = s.lifeline_index, eliminated = s.eliminated, score = s.score,
        correct_count = s.correct_count, points_awarded = s.points_awarded, status = s.status,
        ad_points = s.ad_points, is_retry = s.is_retry, finished_at = s.finished_at
    where id = s.id
$$;

-- Hari aktif dicatat saat beranda dimuat --------------------------------------------
alter function public.get_matches() set schema private;
create function public.get_matches() returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
    insert into private.active_days values (private.current_player(), (now() at time zone 'Asia/Jakarta')::date)
    on conflict do nothing;
    return private.get_matches();
end $$;

-- Peringkat hadiah ------------------------------------------------------------------
create function private.month_start(p_month date) returns timestamptz
language sql immutable set search_path = '' as $$ select p_month::timestamp at time zone 'Asia/Jakarta' $$;

create function private.current_month() returns date
language sql stable set search_path = '' as $$
    select date_trunc('month', now() at time zone 'Asia/Jakarta')::date
$$;

-- Satu tebakan (menurut kickoff) atau satu kuis yang pertama kali diselesaikan = satu aktivitas.
create function private.month_activity(p_month date) returns table (user_id uuid, activity bigint)
language sql stable security definer set search_path = '' as $$
    select x.user_id, count(*) from (
        select p.user_id from public.predictions p join public.matches m on m.id = p.match_id
        where m.kickoff_time >= private.month_start(p_month)
          and m.kickoff_time < private.month_start((p_month + interval '1 month')::date)
        union all
        select s.user_id from public.quiz_sessions s
        where s.status = 'FINISHED' and not s.is_retry
          and s.finished_at >= private.month_start(p_month)
          and s.finished_at < private.month_start((p_month + interval '1 month')::date)
    ) x group by x.user_id
$$;

-- Seri dipecah oleh siapa yang lebih dulu mencapai poinnya. Yang tidak memenuhi syarat dilewati.
create function private.prize_ranking(p_month date) returns table (
    user_id uuid, points bigint, base_points bigint, rank bigint,
    active_days bigint, activity bigint, eligible boolean, prize_position bigint
) language sql stable security definer set search_path = '' as $$
    with pts as (
        select l.user_id, sum(l.points) points, sum(l.base_points) base_points,
               max(l.occurred_at) filter (where l.base_points > 0) last_at
        from public.points_ledger l
        where l.occurred_at >= private.month_start(p_month)
          and l.occurred_at < private.month_start((p_month + interval '1 month')::date)
        group by l.user_id having sum(l.base_points) > 0
    ), x as (
        select p.*, row_number() over (order by p.base_points desc, p.last_at, p.user_id) rank,
               (select count(*) from private.active_days d where d.user_id = p.user_id
                and d.day >= p_month and d.day < p_month + interval '1 month') active_days,
               coalesce(a.activity, 0) activity
        from pts p left join private.month_activity(p_month) a on a.user_id = p.user_id
    ), y as (
        select x.*, coalesce(x.active_days >= c.min_active_days and x.activity >= c.min_activity, false) eligible
        from x left join private.campaigns c on c.month = p_month
    )
    select y.user_id, y.points, y.base_points, y.rank, y.active_days, y.activity, y.eligible,
           case when y.eligible then count(*) filter (where y.eligible) over (order by y.rank) end
    from y
$$;

create function private.campaign_progress(p_month date) returns bigint
language plpgsql security definer set search_path = '' as $$
declare v_count bigint := (select coalesce(sum(activity), 0) from private.month_activity(p_month));
begin
    update private.campaigns set unlocked_at = now()
    where month = p_month and is_published and unlocked_at is null and v_count >= target_activity;
    return v_count;
end $$;

-- Untuk kartu hadiah di aplikasi; null bila tidak ada hadiah bulan ini.
create function public.get_campaign() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    v_user uuid := private.current_player();
    v_month date := private.current_month();
    v_progress bigint;
    c private.campaigns;
begin
    perform 1 from private.campaigns where month = v_month and is_published;
    if not found then return null; end if;
    v_progress := private.campaign_progress(v_month);
    select * into c from private.campaigns where month = v_month;
    return jsonb_build_object(
        'prize_title', c.prize_title, 'prize_image_url', c.prize_image_url,
        'consolation_title', c.consolation_title, 'terms', c.terms, 'winner_count', c.winner_count,
        'target', c.target_activity, 'progress', v_progress, 'unlocked', c.unlocked_at is not null,
        'min_active_days', c.min_active_days, 'min_activity', c.min_activity,
        'my_active_days', (select count(*) from private.active_days
                           where user_id = v_user and day >= v_month and day < v_month + interval '1 month'),
        'my_activity', coalesce((select activity from private.month_activity(v_month) where user_id = v_user), 0),
        'my_points', coalesce((select base_points from private.prize_ranking(v_month) where user_id = v_user), 0),
        'my_rank', (select rank from private.prize_ranking(v_month) where user_id = v_user));
end $$;

revoke execute on all functions in schema private from public, anon, authenticated;
revoke execute on function public.get_matches(), public.get_campaign() from public, anon, authenticated;
grant execute on function public.get_matches(), public.get_campaign() to authenticated;
