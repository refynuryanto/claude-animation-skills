-- Paket gratis API-Football menolak /fixtures?ids=..., jadi skor diambil lewat /fixtures?date=...
-- (days_ahead = 1 menandai paket gratis, yang hanya membuka kemarin s.d. besok).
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
    v_free boolean := v_ahead = 1;
    v_oldest timestamptz := case when v_ahead = 1 then (v_today - 1)::timestamp at time zone 'utc' else now() - interval '3 days' end;
    v_score_days date[] := '{}';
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
          and kickoff_time between v_oldest and now()
          and (polled_at is null or polled_at < now() - case
                when now() < kickoff_time + interval '105 minutes'
                    then case when league_name = v_label then v_league else v_play end
                when now() < kickoff_time + interval '4 hours' then v_end
                else interval '3 hours' end)
    ) then
        with picked as (
            select id from public.matches
            where external_id is not null and not is_manual and status in ('UPCOMING', 'LIVE')
              and kickoff_time between v_oldest and now()
            order by polled_at nulls first, kickoff_time limit 20
        ), claimed as (
            update public.matches m set polled_at = now() from picked where m.id = picked.id
            returning m.external_id, (m.kickoff_time at time zone 'utc')::date as day
        )
        select array_agg(external_id), array_agg(distinct day) into v_ids, v_score_days from claimed;
        if v_free then
            -- Satu permintaan per tanggal sudah memuat skor semua liga pada hari itu.
            v_score_days := array(select unnest(v_score_days) except select unnest(v_days) order by 1 desc limit v_left);
            v_days := v_days || v_score_days;
            v_left := v_left - cardinality(v_score_days);
            v_ids := '{}';
        else
            v_left := v_left - 1;
        end if;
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
