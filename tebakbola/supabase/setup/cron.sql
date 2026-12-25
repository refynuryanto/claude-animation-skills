-- Jalankan di SQL Editor setelah function sync-matches di-deploy. Aman dijalankan ulang.
create extension if not exists pg_cron;
create extension if not exists pg_net;

select vault.create_secret('https://GANTI_REF.supabase.co', 'project_url')
where not exists (select 1 from vault.decrypted_secrets where name = 'project_url');
select vault.create_secret(gen_random_uuid()::text || gen_random_uuid()::text, 'sync_secret')
where not exists (select 1 from vault.decrypted_secrets where name = 'sync_secret');

create or replace function private.call_sync(p_query text default '') returns void
language sql security definer set search_path = '' as $$
    select net.http_post(
        url := (select decrypted_secret from vault.decrypted_secrets where name = 'project_url')
               || '/functions/v1/sync-matches' || p_query,
        headers := jsonb_build_object('x-sync-secret',
            (select decrypted_secret from vault.decrypted_secrets where name = 'sync_secret')),
        timeout_milliseconds := 90000
    );
$$;
revoke execute on function private.call_sync(text) from public, anon, authenticated;

select cron.schedule('sync-matches', '*/5 * * * *', 'select private.call_sync()');
select private.call_sync('?mode=check');  -- daftar liga Indonesia untuk dicocokkan (2 permintaan)

-- Menghentikan: select cron.unschedule('sync-matches');
