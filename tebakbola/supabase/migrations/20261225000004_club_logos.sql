-- Logo klub dari API-Football. Logo adalah merek dagang klub; pengelola aplikasi memilih memakainya.
create or replace function public.sync_apply(p_day date, p_fixtures jsonb, p_error text default null) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_updated int; v_inserted int;
begin
    perform set_config('app.sync', 'on', true);

    update public.matches m set
        league_name = f.league_name, home_team = f.home_team, away_team = f.away_team,
        home_logo_url = coalesce(f.home_logo_url, m.home_logo_url),
        away_logo_url = coalesce(f.away_logo_url, m.away_logo_url),
        kickoff_time = f.kickoff_time, status = f.status,
        home_score = f.home_score, away_score = f.away_score
    from jsonb_to_recordset(p_fixtures) as f(external_id bigint, league_name text, home_team text,
        away_team text, home_logo_url text, away_logo_url text, kickoff_time timestamptz, status text, home_score int, away_score int)
    where m.external_id = f.external_id and not m.is_manual
      and (m.league_name, m.home_team, m.away_team, m.home_logo_url, m.away_logo_url, m.kickoff_time, m.status, m.home_score, m.away_score)
          is distinct from (f.league_name, f.home_team, f.away_team,
              coalesce(f.home_logo_url, m.home_logo_url), coalesce(f.away_logo_url, m.away_logo_url), f.kickoff_time, f.status, f.home_score, f.away_score);
    get diagnostics v_updated = row_count;

    -- Yang baru hanya ditambahkan selagi masih bisa ditebak.
    insert into public.matches (external_id, league_name, home_team, away_team, home_logo_url, away_logo_url, kickoff_time)
    select f.external_id, f.league_name, f.home_team, f.away_team, f.home_logo_url, f.away_logo_url, f.kickoff_time
    from jsonb_to_recordset(p_fixtures) as f(external_id bigint, league_name text, home_team text,
        away_team text, home_logo_url text, away_logo_url text, kickoff_time timestamptz, status text)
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
