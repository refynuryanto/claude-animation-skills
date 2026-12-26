import assert from "node:assert/strict";
import { test } from "node:test";
import { guessCategory, parseShareText } from "./product-text.ts";

test("teks bagikan dari aplikasi toko", () => {
  assert.deepEqual(parseShareText("Cek Jersey Timnas Home 2026 dengan harga Rp99.000. Dapatkan di Shopee sekarang! https://s.shopee.co.id/abc?x=1"),
    { url: "https://s.shopee.co.id/abc?x=1", title: "Jersey Timnas Home 2026", price: "Rp99.000" });
  assert.deepEqual(parseShareText("Beli Sepatu Futsal seharga Rp 99.000 - Rp 150.000 https://shope.ee/x."),
    { url: "https://shope.ee/x", title: "Sepatu Futsal", price: "Rp 99.000 - Rp 150.000" });
});
test("tautan saja tidak mengarang nama atau harga", () => {
  assert.deepEqual(parseShareText(" https://s.shopee.co.id/abc "), { url: "https://s.shopee.co.id/abc", title: null, price: null });
  assert.equal(parseShareText("tanpa tautan").url, null);
});
test("tebakan kategori", () => {
  assert.deepEqual(["Jersey Persija", "Sepatu Bola Pria", "Bola Futsal No 4", "Meja lipat"].map(guessCategory), ["Jersey", "Sepatu", "Bola", null]);
});
