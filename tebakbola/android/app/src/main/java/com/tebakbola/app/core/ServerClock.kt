package com.tebakbola.app.core

import android.os.SystemClock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * Jam server untuk tampilan. Dihitung dari waktu server terakhir + elapsedRealtime, sehingga
 * mengubah jam perangkat tidak berpengaruh.
 */
class ServerClock(private val elapsedMs: () -> Long = SystemClock::elapsedRealtime) {
    @Volatile private var bootTime: Instant? = null

    fun sync(serverTime: Instant) {
        bootTime = serverTime - elapsedMs().milliseconds
    }

    /** Sebelum sinkron pertama memakai jam perangkat; server tetap menjadi penentu. */
    fun now(): Instant = bootTime?.plus(elapsedMs().milliseconds) ?: Clock.System.now()
}
