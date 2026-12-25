-- Jadwal & skor otomatis dari API-Football. Edge Function sync-matches memanggil sync_plan()
-- untuk tahu apa yang perlu diambil, lalu sync_apply() untuk menyimpannya.

alter table public.matches drop constraint matches_status_check;
alter table public.matches add constraint matches_status_check
    check (status in ('UPCOMING', 'LIVE', 'FINISHED', 'CANCELLED'));
alter table public.matches
    add column external_id bigint unique,               -- fixture.id; null = dibuat manual
    add column is_manual boolean not null default false, -- true = robot tidak menyentuh baris ini
    add column polled_at timestamptz;

alter table private.settings add column daily_quota int not null default 100;  -- sesuai paket API

-- Yang diikuti: satu liga (league_id) atau satu tim di semua kompetisi (team_name persis).
create table private.sync_sources (
    label text primary key,                             -- nama yang tampil di aplikasi
    league_id int,
    team_name text,
    is_active boolean not null default true,
    check (num_nonnulls(league_id, team_name) = 1)
);
insert into private.sync_sources (label, league_id, team_name) values
    ('Timnas Indonesia', null, 'Indonesia'),
    ('Liga 1 Indonesia', 274, null),
    ('Liga Inggris', 39, null),
    ('La Liga', 140, null),
    ('Liga Champions', 2, null);

create table private.sync_days (
    day date primary key,
    synced_at timestamptz not null,
    error text                                          -- pesan terakhir bila gagal
);
create table private.sync_usage (day date primary key, requests int not null);

-- Suntingan admin pada pertandingan dari API otomatis dikunci dari robot.
create function private.mark_manual_edit() returns trigger
language plpgsql set search_path = '' as $$
begin
    if new.external_id is not null and coalesce(current_setting('app.sync', true), '') <> 'on' then
        new.is_manual := true;
    end if;
    return new;
end $$;
create trigger matches_mark_manual
    before update of home_score, away_score, status, kickoff_time on public.matches
    for each row when ((old.home_score, old.away_score, old.status, old.kickoff_time)
        is distinct from (new.home_score, new.away_score, new.status, new.kickoff_time))
    execute function private.mark_manual_edit();

-- Pertandingan batal mengembalikan jatah 2x.
create or replace function private.double_used(p_user uuid, p_kickoff timestamptz) returns boolean
language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.predictions p join public.matches m on m.id = p.match_id
        where p.user_id = p_user and p.is_double_points and m.status <> 'CANCELLED'
          and private.period_start('week', m.kickoff_time) = private.period_start('week', p_kickoff)
    )
$$;

-- Memilih pekerjaan untuk satu putaran (maks. 3 tanggal + 1 permintaan skor) dan mencatat kuotanya.
create function public.sync_plan() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    v_quota int := (select daily_quota from private.settings);
    v_today date := (now() at time zone 'utc')::date;
    v_left int;
    v_days date[];
    v_ids bigint[] := '{}';
    v_play interval := case when v_quota < 1000 then interval '29 minutes' else interval '9 minutes' end;
    v_end interval := case when v_quota < 1000 then interval '9 minutes' else interval '4 minutes' end;
begin
    -- Sisakan 5% agar tidak pernah melewati batas paket.
    v_left := floor(v_quota * 0.95) - coalesce((select requests from private.sync_usage where day = v_today), 0);

    -- Kemarin s.d. 7 hari ke depan. Hari terdekat atau yang gagal tiap 6 jam, sisanya tiap 24 jam.
    select coalesce(array_agg(day order by day), '{}') into v_days from (
        select d::date as day
        from generate_series(v_today - 1, v_today + 7, interval '1 day') d
        left join private.sync_days s on s.day = d::date
        where s.day is null or s.synced_at < now()
            - case when d::date <= v_today + 1 or s.error is not null then interval '6 hours' else interval '24 hours' end
        order by s.synced_at nulls first, d
        limit least(3, greatest(v_left, 0))
    ) x;
    v_left := v_left - cardinality(v_days);

    -- Skor: jarang selama pertandingan, rapat menjelang usai. Bila satu sudah waktunya, ikutkan
    -- semua yang sedang berjalan karena biayanya tetap satu permintaan.
    if v_left > 0 and exists (
        select 1 from public.matches
        where external_id is not null and not is_manual and status in ('UPCOMING', 'LIVE')
          and kickoff_time between now() - interval '3 days' and now()
          and (polled_at is null or polled_at < now() - case
                when now() < kickoff_time + interval '105 minutes' then v_play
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
    end if;

    insert into private.sync_usage as u values (v_today, cardinality(v_days) + (cardinality(v_ids) > 0)::int)
    on conflict (day) do update set requests = u.requests + excluded.requests;

    return jsonb_build_object('days', to_jsonb(v_days), 'fixture_ids', to_jsonb(v_ids),
        'sources', (select coalesce(jsonb_agg(jsonb_build_object(
                'label', label, 'league_id', league_id, 'team_name', team_name)
                order by team_name nulls last), '[]'::jsonb)
            from private.sync_sources where is_active));
end $$;

-- p_day diisi bila data berasal dari pengambilan jadwal harian.
create function public.sync_apply(p_day date, p_fixtures jsonb, p_error text default null) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_updated int; v_inserted int;
begin
    perform set_config('app.sync', 'on', true);

    update public.matches m set
        league_name = f.league_name, home_team = f.home_team, away_team = f.away_team,
        kickoff_time = f.kickoff_time, status = f.status,
        home_score = f.home_score, away_score = f.away_score
    from jsonb_to_recordset(p_fixtures) as f(external_id bigint, league_name text, home_team text,
        away_team text, kickoff_time timestamptz, status text, home_score int, away_score int)
    where m.external_id = f.external_id and not m.is_manual
      and (m.league_name, m.home_team, m.away_team, m.kickoff_time, m.status, m.home_score, m.away_score)
          is distinct from (f.league_name, f.home_team, f.away_team, f.kickoff_time, f.status, f.home_score, f.away_score);
    get diagnostics v_updated = row_count;

    -- Yang baru hanya ditambahkan selagi masih bisa ditebak.
    insert into public.matches (external_id, league_name, home_team, away_team, kickoff_time)
    select f.external_id, f.league_name, f.home_team, f.away_team, f.kickoff_time
    from jsonb_to_recordset(p_fixtures) as f(external_id bigint, league_name text, home_team text,
        away_team text, kickoff_time timestamptz, status text)
    where f.status = 'UPCOMING' and f.kickoff_time > now()
    on conflict (external_id) do nothing;
    get diagnostics v_inserted = row_count;

    if p_day is not null then
        insert into private.sync_days values (p_day, now(), p_error)
        on conflict (day) do update set synced_at = excluded.synced_at, error = excluded.error;
        delete from private.sync_days where day < current_date - 30;
    end if;
    perform set_config('app.sync', '', true);
    return jsonb_build_object('inserted', v_inserted, 'updated', v_updated);
end $$;

-- Sama seperti sebelumnya, tetapi pertandingan batal hanya tampil bagi yang sudah menebaknya.
create or replace function public.get_matches() returns jsonb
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
            ) order by (m.status in ('FINISHED', 'CANCELLED')), m.kickoff_time)
            from public.matches m
            left join public.predictions p on p.match_id = m.id and p.user_id = v_user
            where m.kickoff_time between now() - interval '3 days' and now() + interval '14 days'
              and (m.status <> 'CANCELLED' or p.id is not null)
        ), '[]'::jsonb));
end $$;

revoke execute on function private.mark_manual_edit() from public, anon, authenticated;
revoke execute on function public.sync_plan(), public.sync_apply(date, jsonb, text) from public, anon, authenticated;
grant execute on function public.sync_plan(), public.sync_apply(date, jsonb, text) to service_role;
