-- Kata sandi antara cron dan function sync-matches disimpan di Vault (dibuat oleh setup/cron.sql).
create function public.check_sync_secret(p_secret text) returns boolean
language sql stable security definer set search_path = '' as $$
    select exists (select 1 from vault.decrypted_secrets where name = 'sync_secret' and decrypted_secret = p_secret)
$$;
revoke execute on function public.check_sync_secret(text) from public, anon, authenticated;
grant execute on function public.check_sync_secret(text) to service_role;
