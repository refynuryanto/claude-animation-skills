package com.tebakbola.app.core

import com.tebakbola.app.domain.GameError
import com.tebakbola.app.domain.GameException
import kotlinx.coroutines.CancellationException

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Failed(val error: GameError) : Load<Nothing>
    data class Ready<T>(val data: T) : Load<T>
}

fun <T> Load<T>.dataOrNull(): T? = (this as? Load.Ready)?.data

/** Menjalankan [block]; kegagalan diteruskan sebagai [GameError] tanpa menelan pembatalan coroutine. */
suspend fun attempt(onError: suspend (GameError) -> Unit, block: suspend () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: GameException) {
        onError(e.error)
    }
}

/** Muat ulang tanpa menghapus data yang sudah tampil bila gagal. */
suspend fun <T> reload(current: Load<T>, fetch: suspend () -> T): Load<T> {
    var result = current
    attempt({ if (current !is Load.Ready) result = Load.Failed(it) }) { result = Load.Ready(fetch()) }
    return result
}
