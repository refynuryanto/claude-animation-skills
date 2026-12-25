-- Paket gratis API-Football hanya membuka kemarin s.d. besok: days_ahead = 1. Paket berbayar: 7.
alter table private.settings add column if not exists days_ahead int not null default 7 check (days_ahead between 1 and 7);

create or replace function public.sync_plan() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    v_quota int := (select daily_quota from private.settings);
    v_today date := (now() at time zone 'utc')::date;
    v_ahead int := (select days_ahead from private.settings);
    v_left int;
    v_days date[];
    v_ids bigint[] := '{}';
    v_play interval := case when v_quota < 1000 then interval '29 minutes' else interval '9 minutes' end;
    v_end interval := case when v_quota < 1000 then interval '9 minutes' else interval '4 minutes' end;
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
