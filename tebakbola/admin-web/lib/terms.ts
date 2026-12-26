import { monthLabel, number } from "./format.ts";

interface Fields {
  prize_title: string; consolation_title: string; target_activity: number;
  min_active_days: number; min_activity: number; winner_count: number;
}

/** Bagian dalam [kurung siku] adalah keputusan pengelola; panel menolak menerbitkan selama masih ada. */
export const termsTemplate = (month: string, f: Fields) => `SYARAT & KETENTUAN HADIAH ${monthLabel(month).toUpperCase()}

1. Penyelenggara: Nasaka Labs, pengelola SLW Skor. Google bukan sponsor dan tidak terlibat dalam program ini.
2. Periode: ${monthLabel(month)}, dari awal sampai akhir bulan (WIB).
3. Gratis. Tidak ada pembelian atau pembayaran, dan menonton iklan tidak diperlukan serta tidak menambah peluang menang.
4. Hadiah utama: ${f.prize_title || "[nama hadiah]"} untuk ${f.winner_count} pemenang.
5. Hadiah utama terbuka bila seluruh pemain bersama-sama mencapai ${number(f.target_activity)} aktivitas dalam periode ini. Satu tebakan skor atau satu kuis yang pertama kali diselesaikan dihitung satu aktivitas.
6. Bila target tidak tercapai, ${f.consolation_title ? `hadiah diganti dengan: ${f.consolation_title}.` : "hadiah utama tidak diberikan pada periode ini."}
7. Pemenang adalah pemain dengan poin hadiah tertinggi yang membuka aplikasi minimal ${f.min_active_days} hari dan punya minimal ${f.min_activity} aktivitas. Bila peringkat di atasnya tidak memenuhi syarat, hak turun ke peringkat berikutnya.
8. Poin hadiah berasal dari ketepatan tebakan dan jawaban kuis. Bonus 2x poin, bantuan 50:50, dan ulang kuis tidak dihitung. Bila poin sama, yang lebih dulu mencapainya menang.
9. Pemenang dihubungi lewat email akun Google-nya paling lambat [7] hari setelah periode berakhir dan harus membalas dalam [14] hari. Lewat dari itu, hak turun ke pemain berikutnya.
10. Pengiriman hanya ke alamat di Indonesia. Ongkos kirim dan pajak hadiah ditanggung [pengelola / pemenang].
11. Peserta berusia 13 tahun ke atas. Pemenang di bawah 18 tahun perlu persetujuan orang tua atau wali.
12. Satu orang satu akun. Akun ganda, bot, atau kecurangan lain digugurkan. Pengelola dan keluarganya tidak berhak menang.
13. Hadiah tidak bisa ditukar uang. Data pemenang hanya dipakai untuk mengirim hadiah.
14. Pertanyaan: edoworldsoftware@gmail.com`;
