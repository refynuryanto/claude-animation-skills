-- Toko. Akun 5 admin, akun 9 pemain. Penolakan pemain/anon untuk semua fungsi admin_* diuji di campaign.sql.
reset role; delete from affiliate_products; set role authenticated; select t.login(5);
select t.throws('select admin_save_product(null, ''Jersey'', ''Rp 1'', ''http://x/a.jpg'', ''https://s.id/a'', true)', 'INVALID_INPUT', 'gambar tanpa https ditolak');
select t.throws('select admin_save_product(null, ''Jersey'', ''Rp 1'', ''https://x/a.jpg'', ''javascript:alert(1)'', true)', 'INVALID_INPUT', 'tautan bukan https ditolak');
select admin_save_product(null, ' Jersey ', 'Rp 199.000', 'https://x/a.jpg', 'https://s.id/a', true);
select t.login(9);
select t.ok((select title from affiliate_products) = 'Jersey', 'produk aktif terlihat pemain');
select t.throws('insert into affiliate_products (title, price_label, image_url, affiliate_url) values (''a'',''b'',''c'',''https://d'')', 'permission denied', 'pemain tak bisa menulis produk');
select t.login(5);
select admin_save_product((admin_products() #>> '{0,id}')::uuid, 'Jersey 2', 'Rp 5', 'https://x/b.jpg', 'https://s.id/b', false);
select t.ok(admin_products() #>> '{0,title}' = 'Jersey 2' and jsonb_array_length(admin_products()) = 1, 'produk diubah, bukan digandakan');
select t.login(9); select t.ok(not exists (select 1 from affiliate_products), 'produk nonaktif tersembunyi');
select t.login(5); select admin_delete_product((admin_products() #>> '{0,id}')::uuid);
select t.ok(admin_products() = '[]', 'produk terhapus');
select t.throws('select admin_delete_product(gen_random_uuid())', 'PRODUCT_NOT_FOUND', 'produk tak dikenal');
reset role;
