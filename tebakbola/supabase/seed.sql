-- Data contoh untuk PENGEMBANGAN. Jangan jalankan di produksi.
update private.settings set require_ssv = false;   -- iklan uji Google tidak mengirim callback SSV

insert into public.matches (league_name, home_team, away_team, kickoff_time) values
    ('Contoh Liga Indonesia', 'Persija Jakarta', 'Persib Bandung', now() + interval '1 day'),
    ('Contoh Liga Indonesia', 'Persebaya Surabaya', 'Arema FC', now() + interval '2 days'),
    ('Contoh Liga Eropa', 'Arsenal', 'Liverpool', now() + interval '3 days'),
    ('Contoh Liga Eropa', 'Barcelona', 'Real Madrid', now() + interval '10 minutes');

with q as (
    insert into public.quizzes (title, category) values ('Pemanasan: Piala Dunia', 'Sejarah') returning id
)
insert into public.quiz_questions
    (quiz_id, question_text, option_a, option_b, option_c, option_d, correct_option)
select q.id, v.* from q, (values
    ('Negara mana juara Piala Dunia 2022?', 'Prancis', 'Argentina', 'Brasil', 'Kroasia', 'B'),
    ('Di negara mana Piala Dunia pertama (1930) digelar?', 'Uruguay', 'Italia', 'Brasil', 'Prancis', 'A'),
    ('Siapa top skor Piala Dunia 2014?', 'Lionel Messi', 'Thomas Müller', 'Neymar', 'James Rodríguez', 'D'),
    ('Negara dengan gelar Piala Dunia putra terbanyak?', 'Jerman', 'Italia', 'Brasil', 'Argentina', 'C'),
    ('Siapa juara Piala Dunia 2010?', 'Belanda', 'Spanyol', 'Jerman', 'Uruguay', 'B')
) v;

insert into public.monthly_prizes (month, title, description, terms) values
    (date_trunc('month', now() at time zone 'Asia/Jakarta')::date, 'Hadiah bulan ini (contoh)',
     'Juara 1-3 mendapat merchandise dari pengelola.',
     'Contoh. Ganti dengan syarat & ketentuan resmi: periode, cara menang, cara klaim, kontak pengelola. Google bukan sponsor dan tidak terlibat dalam promosi ini.');
