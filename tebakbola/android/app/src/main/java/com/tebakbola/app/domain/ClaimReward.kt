package com.tebakbola.app.domain

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/**
 * Konfirmasi AdMob sampai ke server lewat jalur terpisah dan bisa telat beberapa detik setelah
 * iklan ditutup, jadi klaim diulang selama server masih menjawab REWARD_PENDING.
 */
suspend fun <T> claimReward(attempts: Int = 8, claim: suspend () -> T): T {
    repeat(attempts - 1) {
        try {
            return claim()
        } catch (e: GameException) {
            if (e.error != GameError.REWARD_PENDING) throw e
        }
        delay(1500.milliseconds)
    }
    return claim()
}
