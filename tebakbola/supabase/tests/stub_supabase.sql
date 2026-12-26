-- Tiruan minimal lingkungan Supabase agar migrasi bisa diuji di PostgreSQL biasa.
do $$ begin
    if not exists (select 1 from pg_roles where rolname = 'anon') then create role anon; end if;
    if not exists (select 1 from pg_roles where rolname = 'authenticated') then create role authenticated; end if;
    if not exists (select 1 from pg_roles where rolname = 'service_role') then create role service_role bypassrls; end if;
end $$;
create schema auth;
grant usage on schema auth, public to anon, authenticated, service_role;
create table auth.users (id uuid primary key, email text, raw_user_meta_data jsonb default '{}');
create function auth.uid() returns uuid language sql stable as
    $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
alter default privileges in schema public grant all on tables to anon, authenticated, service_role;
alter default privileges in schema public grant execute on functions to anon, authenticated, service_role;

create schema vault;
create table vault.decrypted_secrets (name text unique, decrypted_secret text);
create function vault.create_secret(s text, n text) returns void language sql as
    $$ insert into vault.decrypted_secrets values (n, s) $$;
create schema cron;
create table cron.job (jobname text primary key, schedule text, command text, active boolean default true);
create function cron.schedule(n text, s text, c text) returns void language sql as
    $$ insert into cron.job values (n, s, c) on conflict (jobname) do update set command = c $$;
create schema net;
create table net._http_response (id bigint generated always as identity, status_code int, content text,
    error_msg text, created timestamptz default now());
create table net.sent (url text, headers jsonb);
create function net.http_post(url text, headers jsonb, timeout_milliseconds int) returns void language sql as
    $$ insert into net.sent values (url, headers) $$;
