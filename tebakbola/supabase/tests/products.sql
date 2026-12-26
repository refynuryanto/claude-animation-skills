-- Toko. Akun 5 admin, akun 9 pemain. Penolakan pemain/anon untuk semua fungsi admin_* diuji di campaign.sql.
reset role; delete from affiliate_products; set role authenticated; select t.login(5);
select t.throws('select admin_save_product(null, ''Jersey'', ''Rp 1'', ''http://x/a.jpg'', ''https://s.id/a'', true, ''Jersey'')', 'INVALID_INPUT', 'gambar tanpa https ditolak');
select t.throws('select admin_save_product(null, ''Jersey'', ''Rp 1'', ''https://x/a.jpg'', ''javascript:alert(1)'', true, ''Jersey'')', 'INVALID_INPUT', 'tautan bukan https ditolak');
select admin_save_product(null, ' Jersey ', 'Rp 199.000', 'https://x/a.jpg', 'https://s.id/a', true, 'Jersey');
select t.login(9);
select t.ok((select title from affiliate_products) = 'Jersey', 'produk aktif terlihat pemain');
select t.throws('insert into affiliate_products (title, price_label, image_url, affiliate_url) values (''a'',''b'',''c'',''https://d'')', 'permission denied', 'pemain tak bisa menulis produk');
select t.login(5);
select admin_save_product((admin_products() #>> '{0,id}')::uuid, 'Jersey 2', 'Rp 5', 'https://x/b.jpg', 'https://s.id/b', false, 'Jersey');
select t.ok(admin_products() #>> '{0,title}' = 'Jersey 2' and jsonb_array_length(admin_products()) = 1, 'produk diubah, bukan digandakan');
select t.login(9); select t.ok(not exists (select 1 from affiliate_products), 'produk nonaktif tersembunyi');
select t.login(5); select admin_save_product(null, 'Kaos', '99000', 'https://x/c.jpg', 'https://s.id/c', true, 'jersey');
select t.ok((select count(distinct x ->> 'category') from jsonb_array_elements(admin_products()) x) = 1, 'huruf besar kecil tetap satu kategori');
select t.ok(admin_products() #>> '{0,price_label}' = 'Rp 99.000', 'harga diberi Rp');
select admin_delete_product((admin_products() #>> '{0,id}')::uuid);
select admin_delete_product((admin_products() #>> '{0,id}')::uuid);
select t.ok(admin_products() = '[]', 'produk terhapus');
select t.throws('select admin_delete_product(gen_random_uuid())', 'PRODUCT_NOT_FOUND', 'produk tak dikenal');
reset role;
select t.ok(private.price_label(v[1]) = v[2], 'harga: ' || v[1] || ' -> ' || v[2]) from (values (array['1250000', 'Rp 1.250.000']), (array['99.000', 'Rp 99.000']),
    (array['Rp99.000', 'Rp 99.000']), (array['rp 1500000', 'Rp 1.500.000']), (array['99.000 - 120.000', 'Rp 99.000 - 120.000']), (array['Rp 5', 'Rp 5']), (array['Mulai Rp 5.000', 'Mulai Rp 5.000'])) x(v);
