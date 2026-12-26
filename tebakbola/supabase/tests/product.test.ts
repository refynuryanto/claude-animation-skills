// Jalankan: node --test tests/product.test.ts
import { test } from "node:test";
import assert from "node:assert/strict";
import { readPage, shopeeIds, storeUrl } from "../functions/product-info/parse.ts";

const page = new URL("https://shopee.co.id/Jersey-Timnas-Home-i.12.345");

test("hanya toko yang dikenal", () => {
  assert.ok(storeUrl("https://s.shopee.co.id/abc"));
  for (const bad of ["http://shopee.co.id/a", "https://shopee.co.id.jahat.com/", "https://jahatshopee.co.id/", "https://169.254.169.254/", "https://shopee.co.id:8443/", "bukan"]) {
    assert.equal(storeUrl(bad), null, bad);
  }
});
test("nomor produk Shopee", () => {
  assert.deepEqual(shopeeIds(page), { shop: "12", item: "345" });
  assert.deepEqual(shopeeIds(new URL("https://shopee.co.id/product/12/345?x=1")), { shop: "12", item: "345" });
  assert.equal(shopeeIds(new URL("https://shopee.co.id/")), null);
});
test("JSON-LD dan tag og", () => {
  const ld = `<script type="application/ld+json">{"@type":"Product","name":"Jersey &amp; Celana","image":["https://x/a.jpg"],"offers":{"lowPrice":"199000.00"}}</script>`;
  assert.deepEqual(readPage(ld, page), { title: "Jersey & Celana", price: "199000", image: "https://x/a.jpg" });
  const og = `<meta content="Jual Bola Futsal | Shopee Indonesia" property="og:title"><meta property="og:image" content="https://x/b.jpg">`;
  assert.deepEqual(readPage(og, page), { title: "Bola Futsal", price: null, image: "https://x/b.jpg" });
});
test("halaman umum: nama dari alamat, tanpa logo toko sebagai gambar produk", () => {
  const generic = `<meta property="og:title" content="Shopee Indonesia | Situs Belanja"><meta property="og:image" content="https://x/logo.png">`;
  assert.equal(readPage(generic, page).title, "Jersey Timnas Home");
  assert.deepEqual(readPage(generic, new URL("https://shopee.co.id/product/1/2")), { title: null, price: null, image: null });
});
