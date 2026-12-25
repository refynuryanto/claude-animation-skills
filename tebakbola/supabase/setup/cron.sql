-- Jalankan sekali di SQL Editor setelah function sync-matches di-deploy.
-- Ganti dua nilai di bawah. SYNC_SECRET harus sama dengan yang disimpan di Edge Functions > Secrets.
create extension if not exists pg_cron;
create extension if not exists pg_net;

select vault.create_secret('https://GANTI_REF.supabase.co', 'project_url');
select vault.create_secret('GANTI_SYNC_SECRET', 'sync_secret');

select cron.schedule('sync-matches', '*/5 * * * *', $$
    select net.http_post(
        url := (select decrypted_secret from vault.decrypted_secrets where name = 'project_url')
               || '/functions/v1/sync-matches',
        headers := jsonb_build_object('x-sync-secret',
            (select decrypted_secret from vault.decrypted_secrets where name = 'sync_secret')),
        timeout_milliseconds := 60000
    );
$$);

-- Menghentikan: select cron.unschedule('sync-matches');
