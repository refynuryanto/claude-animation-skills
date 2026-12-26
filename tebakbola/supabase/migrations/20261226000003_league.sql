-- Tab Liga 1: skor berjalan dan tabel klasemen. Tabel diambil dari API bila paketnya mengizinkan;
-- bila tidak, admin mengisinya sekali dan hasil pertandingan berikutnya ditambahkan otomatis.
alter table private.sync_sources add column show_table boolean not null default false;
update private.sync_sources set show_table = true where league_id = 274;
create unique index sync_sources_one_table on private.sync_sources (show_table) where show_table;

create table private.league_table (
    team text primary key,
    logo_url text,
    win int not null check (win >= 0),
    draw int not null check (draw >= 0),
    loss int not null check (loss >= 0),
    goals_for int not null check (goals_for >= 0),
    goals_against int not null check (goals_against >= 0),
    adjustment int not null default 0,                  -- misalnya -3 karena sanksi
    api_rank int                                        -- urutan resmi; null = dihitung sendiri
);
create table private.league_info (
    id boolean primary key default true check (id),
    source text check (source in ('API', 'MANUAL')),
    updated_at timestamptz,                             -- tabel terakhir diganti
    counted uuid[] not null default '{}',               -- hasil yang sudah termasuk di tabel manual
    checked_at timestamptz,                             -- percobaan terakhir ke API
    error text,
    scores_at timestamptz                               -- skor terakhir diterima dari API
);
insert into private.league_info default values;
revoke all on private.league_table, private.league_info from public, anon, authenticated;

create function private.league_label() returns text
language sql stable security definer set search_path = '' as $$
    select label from private.sync_sources where show_table and is_active
$$;

create function private.league_standings() returns table (
    "position" bigint, team text, logo_url text, played int, win int, draw int, loss int,
    goals_for int, goals_against int, adjustment int, points int
) language sql stable security definer set search_path = '' as $$
    with games as (
        select m.* from public.matches m, private.league_info i
        where i.source = 'MANUAL' and m.status = 'FINISHED' and m.league_name = private.league_label()
          and m.home_score is not null and m.away_score is not null and m.id <> all (i.counted)
          and lower(m.home_team) in (select lower(t.team) from private.league_table t)
          and lower(m.away_team) in (select lower(t.team) from private.league_table t)
    ), added as (
        select s.name, count(*) filter (where s.gf > s.ga) as w, count(*) filter (where s.gf = s.ga) as d,
               count(*) filter (where s.gf < s.ga) as l, sum(s.gf) as gf, sum(s.ga) as ga
        from (select lower(home_team) as name, home_score as gf, away_score as ga from games
              union all select lower(away_team), away_score, home_score from games) s
        group by s.name
    ), total as (
        select t.team, t.api_rank, t.adjustment,
            coalesce(t.logo_url, (select case when lower(m.home_team) = lower(t.team) then m.home_logo_url else m.away_logo_url end
                from public.matches m where m.league_name = private.league_label() and lower(t.team) in (lower(m.home_team), lower(m.away_team))
                order by m.kickoff_time desc limit 1)) as logo_url,
            (t.win + coalesce(a.w, 0))::int as win, (t.draw + coalesce(a.d, 0))::int as draw, (t.loss + coalesce(a.l, 0))::int as loss,
            (t.goals_for + coalesce(a.gf, 0))::int as gf, (t.goals_against + coalesce(a.ga, 0))::int as ga
        from private.league_table t left join added a on a.name = lower(t.team)
    )
    select row_number() over (order by api_rank nulls last, win * 3 + draw + adjustment desc, gf - ga desc, gf desc, team),
        team, logo_url, win + draw + loss, win, draw, loss, gf, ga, adjustment, win * 3 + draw + adjustment
    from total
$$;

create function private.league_rows() returns jsonb
language sql stable security definer set search_path = '' as $$
    select coalesce(jsonb_agg(to_jsonb(s) order by s."position"), '[]'::jsonb) from private.league_standings() s
$$;

create function public.get_league() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare i private.league_info;
begin
    perform private.current_player();
    select * into i from private.league_info;
    return jsonb_build_object(
        'server_time', now(), 'scores_at', i.scores_at, 'official', coalesce(i.source = 'API', false),
        'table_at', case when i.source = 'MANUAL' then greatest(i.updated_at, i.scores_at) else i.updated_at end,
        'standings', private.league_rows(),
        'matches', coalesce((select jsonb_agg(jsonb_build_object(
                'id', m.id, 'league_name', m.league_name,
                'home_team', m.home_team, 'home_logo_url', m.home_logo_url,
                'away_team', m.away_team, 'away_logo_url', m.away_logo_url,
                'kickoff_time', m.kickoff_time, 'status', m.status,
                'home_score', m.home_score, 'away_score', m.away_score) order by m.kickoff_time, m.id)
            from public.matches m
            where m.league_name = private.league_label() and m.status <> 'CANCELLED'
              and m.kickoff_time between now() - interval '7 days' and now() + interval '14 days'), '[]'::jsonb));
end $$;

-- Robot -------------------------------------------------------------------------------
create or replace function public.sync_plan() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    v_quota int := (select daily_quota from private.settings);
    v_today date := (now() at time zone 'utc')::date;
    v_ahead int := (select days_ahead from private.settings);
    v_left int;
    v_days date[];
    v_ids bigint[] := '{}';
    v_label text := private.league_label();
    v_table jsonb;
    v_play interval := case when v_quota < 1000 then interval '29 minutes' else interval '9 minutes' end;
    v_end interval := case when v_quota < 1000 then interval '9 minutes' else interval '4 minutes' end;
    v_league interval;
begin
    -- Sisakan 5% agar tidak pernah melewati batas paket.
    v_left := floor(v_quota * 0.95) - coalesce((select requests from private.sync_usage where day = v_today), 0);

    -- Kemarin s.d. days_ahead hari ke depan. Hari terdekat atau yang gagal tiap 6 jam, sisanya tiap 24 jam.
    select coalesce(array_agg(day order by day), '{}') into v_days from (
        select d::date as day
        from generate_series(v_today - 1, v_today + v_ahead, interval '1 day') d
        left join private.sync_days s on s.day = d::date
        where s.day is null or s.synced_at < now()
            - case when d::date <= v_today + 1 or s.error is not null then interval '6 hours' else interval '24 hours' end
        order by s.synced_at nulls first, d
        limit least(3, greatest(v_left, 0))
    ) x;
    v_left := v_left - cardinality(v_days);

    -- Skor: jarang selama pertandingan, rapat menjelang usai. Liga yang punya tab sendiri selalu rapat,
    -- selama kuota hari ini masih longgar. Bila satu sudah waktunya, ikutkan semua yang sedang
    -- berjalan karena biayanya tetap satu permintaan.
    v_league := case when v_left > 40 then v_end else v_play end;
    if v_left > 0 and exists (
        select 1 from public.matches
        where external_id is not null and not is_manual and status in ('UPCOMING', 'LIVE')
          and kickoff_time between now() - interval '3 days' and now()
          and (polled_at is null or polled_at < now() - case
                when now() < kickoff_time + interval '105 minutes'
                    then case when league_name = v_label then v_league else v_play end
                when now() < kickoff_time + interval '4 hours' then v_end
                else interval '3 hours' end)
    ) then
        with picked as (
            select id from public.matches
            where external_id is not null and not is_manual and status in ('UPCOMING', 'LIVE')
              and kickoff_time between now() - interval '3 days' and now()
            order by polled_at nulls first, kickoff_time limit 20
        ), claimed as (
            update public.matches m set polled_at = now() from picked where m.id = picked.id
            returning m.external_id
        )
        select array_agg(external_id) into v_ids from claimed;
        v_left := v_left - 1;
    end if;

    -- Klasemen: sekali sehari, ditambah 3 jam setelah kickoff bila paketnya memang membuka klasemen.
    if v_left > 0 then
        update private.league_info i set checked_at = now()
        where v_label is not null and (i.checked_at is null or i.checked_at < now() - interval '24 hours'
            or (i.error is null and exists (select 1 from public.matches m where m.league_name = v_label
                and m.status = 'FINISHED' and m.kickoff_time + interval '3 hours' > i.checked_at
                and m.kickoff_time + interval '3 hours' <= now())));
        if found then
            select jsonb_build_object('league_id', league_id,
                    'season', extract(year from (now() - interval '6 months'))::int)
                into v_table from private.sync_sources where label = v_label;
        end if;
    end if;

    insert into private.sync_usage as u
    values (v_today, cardinality(v_days) + (cardinality(v_ids) > 0)::int + (v_table is not null)::int)
    on conflict (day) do update set requests = u.requests + excluded.requests;

    return jsonb_build_object('days', to_jsonb(v_days), 'fixture_ids', to_jsonb(v_ids), 'standings', v_table,
        'sources', (select coalesce(jsonb_agg(jsonb_build_object(
                'label', label, 'league_id', league_id, 'team_name', team_name)
                order by team_name nulls last), '[]'::jsonb)
            from private.sync_sources where is_active));
end $$;

alter function public.sync_apply(date, jsonb, text) set schema private;
create function public.sync_apply(p_day date, p_fixtures jsonb, p_error text default null) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
    update private.league_info set scores_at = now()
    where exists (select 1 from jsonb_array_elements(p_fixtures) f where f ->> 'league_name' = private.league_label());
    return private.sync_apply(p_day, p_fixtures, p_error);
end $$;

create function public.sync_standings(p_rows jsonb, p_error text default null) returns int
language plpgsql security definer set search_path = '' as $$
declare v_count int := 0;
begin
    if p_error is null and jsonb_array_length(p_rows) > 0 then
        delete from private.league_table where true;
        insert into private.league_table
        select r.team, r.logo_url, r.win, r.draw, r.loss, r.goals_for, r.goals_against,
               r.points - r.win * 3 - r.draw, r.rank
        from jsonb_to_recordset(p_rows) as r(team text, logo_url text, win int, draw int, loss int,
            goals_for int, goals_against int, points int, rank int);
        get diagnostics v_count = row_count;
        update private.league_info set source = 'API', updated_at = now(), counted = '{}', error = null where id;
    else
        update private.league_info set error = coalesce(p_error, 'API tidak punya klasemen untuk musim ini') where id;
    end if;
    return v_count;
end $$;

-- Admin -------------------------------------------------------------------------------
create function public.admin_league() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare i private.league_info;
begin
    perform private.require_admin();
    select * into i from private.league_info;
    return jsonb_build_object('label', private.league_label(), 'source', i.source, 'updated_at', i.updated_at,
        'checked_at', i.checked_at, 'error', i.error, 'standings', private.league_rows(),
        -- Nama yang dipakai robot tetapi tidak ada di tabel: hasilnya tidak akan ikut dihitung.
        'unknown', coalesce((select jsonb_agg(distinct x.team order by x.team) from (
            select home_team as team from public.matches where league_name = private.league_label() and status <> 'CANCELLED'
                and kickoff_time > now() - interval '60 days'
            union select away_team from public.matches where league_name = private.league_label() and status <> 'CANCELLED'
                and kickoff_time > now() - interval '60 days') x
            where lower(x.team) not in (select lower(t.team) from private.league_table t)), '[]'::jsonb));
end $$;

create function public.admin_save_league(p_rows jsonb) returns void
language plpgsql security definer set search_path = '' as $$
declare v_logos jsonb;
begin
    perform private.require_admin();
    if jsonb_typeof(p_rows) is distinct from 'array' or jsonb_array_length(p_rows) not between 2 and 30
       or exists (select 1 from jsonb_array_elements(p_rows) r where coalesce(trim(r ->> 'team'), '') = '')
       or (select count(distinct lower(trim(r ->> 'team'))) from jsonb_array_elements(p_rows) r) <> jsonb_array_length(p_rows) then
        raise exception 'INVALID_INPUT';
    end if;
    v_logos := (select jsonb_object_agg(lower(team), logo_url) from private.league_table);
    delete from private.league_table where true;
    insert into private.league_table
    select trim(r.team), v_logos ->> lower(trim(r.team)), r.win, r.draw, r.loss, r.goals_for, r.goals_against, coalesce(r.adjustment, 0), null
    from jsonb_to_recordset(p_rows) as r(team text, win int, draw int, loss int, goals_for int, goals_against int, adjustment int);
    update private.league_info set source = 'MANUAL', updated_at = now(), counted = coalesce((
        select array_agg(id) from public.matches where league_name = private.league_label() and status = 'FINISHED'), '{}') where id;
end $$;

revoke execute on all functions in schema private from public, anon, authenticated;
revoke execute on function public.get_league(), public.admin_league(), public.admin_save_league(jsonb),
    public.sync_apply(date, jsonb, text), public.sync_standings(jsonb, text) from public, anon, authenticated;
grant execute on function public.get_league(), public.admin_league(), public.admin_save_league(jsonb) to authenticated;
grant execute on function public.sync_apply(date, jsonb, text), public.sync_standings(jsonb, text) to service_role;
