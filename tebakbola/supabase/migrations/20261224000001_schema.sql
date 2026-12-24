-- TebakBola: tabel, constraint, RLS.
-- Prinsip: klien hanya MEMBACA tabel publik; semua perubahan lewat RPC (migrasi 2 & 3).

create schema if not exists private;            -- tidak diekspos PostgREST
revoke all on schema private from public, anon, authenticated;

-- 1. Pengguna. Poin tidak disimpan di sini, melainkan dijumlah dari points_ledger.
create table public.users (
    id uuid primary key references auth.users(id) on delete cascade,
    username text not null check (username ~ '^[A-Za-z0-9_]{3,20}$'),
    avatar_url text,
    favorite_team text check (char_length(favorite_team) <= 50),
    fcm_token text,
    created_at timestamptz not null default now()
);
create unique index users_username_key on public.users (lower(username));

-- 2. Pertandingan
create table public.matches (
    id uuid primary key default gen_random_uuid(),
    league_name text not null,
    home_team text not null,
    home_logo_url text,
    away_team text not null,
    away_logo_url text,
    kickoff_time timestamptz not null,
    home_score int check (home_score >= 0),
    away_score int check (away_score >= 0),
    status text not null default 'UPCOMING' check (status in ('UPCOMING', 'LIVE', 'FINISHED')),
    created_at timestamptz not null default now(),
    constraint finished_needs_score check (
        status <> 'FINISHED' or (home_score is not null and away_score is not null)
    )
);
create index matches_kickoff_idx on public.matches (kickoff_time);

-- 3. Tebakan
create table public.predictions (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.users(id) on delete cascade,
    match_id uuid not null references public.matches(id) on delete cascade,
    predicted_home int not null check (predicted_home between 0 and 20),
    predicted_away int not null check (predicted_away between 0 and 20),
    is_double_points boolean not null default false,
    points_earned int not null default 0,
    is_calculated boolean not null default false,
    created_at timestamptz not null default now(),
    unique (user_id, match_id)
);
create index predictions_match_idx on public.predictions (match_id);

-- 4 & 5. Kuis dan soal
create table public.quizzes (
    id uuid primary key default gen_random_uuid(),
    title text not null,
    category text,
    is_active boolean not null default true,
    created_at timestamptz not null default now()
);

create table public.quiz_questions (
    id uuid primary key default gen_random_uuid(),
    quiz_id uuid not null references public.quizzes(id) on delete cascade,
    question_text text not null,
    option_a text not null,
    option_b text not null,
    option_c text not null,
    option_d text not null,
    correct_option char(1) not null check (correct_option in ('A', 'B', 'C', 'D')),
    points int not null default 10 check (points >= 0)
);
create index quiz_questions_quiz_idx on public.quiz_questions (quiz_id);

-- 6. Rekap per pengguna per kuis (skor terbaik)
create table public.quiz_attempts (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.users(id) on delete cascade,
    quiz_id uuid not null references public.quizzes(id) on delete cascade,
    score_earned int not null,
    attempt_count int not null default 1,
    updated_at timestamptz not null default now(),
    unique (user_id, quiz_id)
);

-- Satu kali permainan. Timer dan urutan soal dipegang server.
create table public.quiz_sessions (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.users(id) on delete cascade,
    quiz_id uuid not null references public.quizzes(id) on delete cascade,
    question_ids uuid[] not null,
    current_index int not null default 0,       -- jumlah soal yang sudah selesai
    served_at timestamptz,                      -- kapan soal saat ini dikirim; null = belum
    paused_at timestamptz,                      -- timer berhenti selama iklan 50:50
    lifeline_index int,                         -- soal tempat 50:50 dipakai; null = belum
    eliminated text[] not null default '{}',
    score int not null default 0,
    correct_count int not null default 0,
    points_awarded int not null default 0,
    status text not null default 'ACTIVE' check (status in ('ACTIVE', 'FINISHED')),
    created_at timestamptz not null default now()
);
create unique index quiz_sessions_one_active on public.quiz_sessions (user_id, quiz_id)
    where status = 'ACTIVE';

-- 7. Produk afiliasi
create table public.affiliate_products (
    id uuid primary key default gen_random_uuid(),
    title text not null,
    price_label text not null,
    image_url text not null,
    affiliate_url text not null check (affiliate_url like 'https://%'),
    is_active boolean not null default true,
    created_at timestamptz not null default now()
);

-- 8. Hadiah bulanan (banner klasemen)
create table public.monthly_prizes (
    month date primary key check (extract(day from month) = 1),
    title text not null,
    description text not null,
    terms text not null
);

-- 9. Buku besar poin: satu-satunya sumber poin. "Reset" bulanan = filter tanggal.
create table public.points_ledger (
    id bigint generated always as identity primary key,
    user_id uuid not null references public.users(id) on delete cascade,
    points int not null check (points > 0),
    source text not null check (source in ('PREDICTION', 'QUIZ')),
    ref_id uuid not null,                       -- predictions.id atau quiz_sessions.id
    occurred_at timestamptz not null,
    unique (source, ref_id)
);
create index points_ledger_time_idx on public.points_ledger (occurred_at);
create index points_ledger_user_idx on public.points_ledger (user_id);

-- 10. Reward iklan yang dikonfirmasi AdMob (server-side verification)
create table public.ad_rewards (
    id bigint generated always as identity primary key,
    transaction_id text not null unique,        -- mencegah callback diputar ulang
    user_id uuid not null references public.users(id) on delete cascade,
    purpose text not null check (purpose in ('DOUBLE_POINTS', 'RETRY_QUIZ', 'FIFTY_FIFTY')),
    target_id uuid not null,
    created_at timestamptz not null default now(),
    consumed_at timestamptz
);
create index ad_rewards_open_idx on public.ad_rewards (user_id, purpose, target_id)
    where consumed_at is null;

-- Konfigurasi satu baris. require_ssv = false HANYA untuk pengembangan dengan iklan uji.
create table private.settings (
    singleton boolean primary key default true check (singleton),
    require_ssv boolean not null default true
);
insert into private.settings default values;

-- RLS ------------------------------------------------------------------------
alter table public.users enable row level security;
alter table public.matches enable row level security;
alter table public.predictions enable row level security;
alter table public.quizzes enable row level security;
alter table public.quiz_questions enable row level security;
alter table public.quiz_attempts enable row level security;
alter table public.quiz_sessions enable row level security;
alter table public.affiliate_products enable row level security;
alter table public.monthly_prizes enable row level security;
alter table public.points_ledger enable row level security;
alter table public.ad_rewards enable row level security;

-- Supabase memberi hak penuh secara default; cabut, lalu buka seperlunya.
revoke all on all tables in schema public from anon, authenticated;
grant select on public.affiliate_products, public.monthly_prizes to authenticated;

create policy "produk aktif" on public.affiliate_products
    for select to authenticated using (is_active);
create policy "hadiah" on public.monthly_prizes
    for select to authenticated using (true);
-- Tabel lain sengaja tanpa policy: hanya bisa diakses lewat RPC.
