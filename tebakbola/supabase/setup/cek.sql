-- Laporan robot jadwal. Hanya membaca, boleh dijalankan kapan saja.
with checked as (
    select content::jsonb as c from net._http_response
    where status_code = 200 and content like '%indonesian_leagues%' order by created desc limit 1
)
select bagian, keterangan from (
    select 1 as no, '1. Robot' as bagian, coalesce((select 'aktif, tiap 5 menit' from cron.job
        where jobname = 'sync-matches' and active), 'BELUM AKTIF') as keterangan
    union all
    select 2, '2. Panggilan terakhir', to_char(created at time zone 'Asia/Jakarta', 'DD Mon HH24:MI:SS') || ' | '
        || coalesce(status_code::text, 'tanpa jawaban') || ' | ' || left(coalesce(error_msg, content, ''), 400)
    from (select * from net._http_response order by created desc limit 3) r
    union all
    select 3, '3. Jadwal ' || day, coalesce('GAGAL: ' || error, 'berhasil diambil') from private.sync_days
    where day >= (now() at time zone 'utc')::date - 1
    union all
    select 4, '4. Pertandingan mendatang', s.label || ': ' || (select count(*) from public.matches m
        where m.league_name = s.label and m.external_id is not null and m.status = 'UPCOMING')
        || ' (berlogo: ' || (select count(*) from public.matches m where m.league_name = s.label
        and m.external_id is not null and m.status = 'UPCOMING' and m.home_logo_url is not null) || ')'
    from private.sync_sources s where s.is_active
    union all
    select 5, '5. Kuota hari ini', coalesce((select requests from private.sync_usage
        where day = (now() at time zone 'utc')::date), 0) || ' dari ' || daily_quota from private.settings
    union all
    select 5, '5b. Klasemen Liga 1', 'sumber: ' || coalesce(source, 'belum ada') || ' | tim: '
        || (select count(*) from private.league_table) || coalesce(' | jawaban API: ' || error, '') from private.league_info
    union all
    select 6, '6. Liga Indonesia di API', concat_ws(' | ', l ->> 'id', l ->> 'name',
        'musim ' || (l #>> '{current,year}'), 'sampai ' || (l #>> '{current,end}'))
    from checked, jsonb_array_elements(c -> 'indonesian_leagues') l
    union all
    select 7, '7. Timnas di API', concat_ws(' | ', t ->> 'id', t ->> 'name')
    from checked, jsonb_array_elements(c -> 'national_teams') t
) x order by no, bagian, keterangan;
