package com.tebakbola.app.domain

/** Nama enum yang bukan NETWORK/UNKNOWN sama dengan kode `raise exception` di fungsi SQL. */
enum class GameError(val message: String) {
    MATCH_LOCKED("Tebakan sudah ditutup karena pertandingan dimulai."),
    INVALID_SCORE("Skor harus antara 0 dan 20."),
    PREDICTION_REQUIRED("Simpan tebakan dulu sebelum mengaktifkan 2x poin."),
    DOUBLE_ALREADY_USED("Jatah 2x poin minggu ini sudah dipakai."),
    REWARD_PENDING("Iklan belum terkonfirmasi. Coba lagi sebentar lagi."),
    INVALID_USERNAME("Username 3-20 karakter: huruf, angka, atau garis bawah."),
    USERNAME_TAKEN("Username sudah dipakai. Coba yang lain."),
    PROFILE_EXISTS("Profil sudah dibuat."),
    PROFILE_REQUIRED("Lengkapi profil terlebih dahulu."),
    QUIZ_NOT_FOUND("Kuis ini sudah tidak tersedia."),
    SESSION_NOT_FOUND("Sesi kuis tidak ditemukan."),
    QUESTION_MISMATCH("Soal sudah berganti. Memuat ulang."),
    LIFELINE_UNAVAILABLE("Bantuan 50:50 tidak bisa dipakai sekarang."),
    NETWORK("Tidak ada koneksi. Periksa internet lalu coba lagi."),
    UNKNOWN("Terjadi kesalahan. Coba lagi."),
    ;

    companion object {
        fun fromServerMessage(message: String?): GameError =
            entries.firstOrNull { it != NETWORK && it != UNKNOWN && message.orEmpty().contains(it.name) } ?: UNKNOWN
    }
}

class GameException(val error: GameError, cause: Throwable? = null) : Exception(error.name, cause)
