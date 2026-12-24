package com.tebakbola.app.data

import com.tebakbola.app.domain.GameError
import com.tebakbola.app.domain.GameException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import kotlinx.serialization.SerializationException

/** Satu-satunya tempat exception pustaka diterjemahkan menjadi [GameException]. */
internal suspend fun <T> guarded(block: suspend () -> T): T = try {
    block()
} catch (e: RestException) {
    throw GameException(GameError.fromServerMessage(e.message), e)
} catch (e: HttpRequestException) {
    throw GameException(GameError.NETWORK, e)
} catch (e: HttpRequestTimeoutException) {
    throw GameException(GameError.NETWORK, e)
} catch (e: IOException) {
    throw GameException(GameError.NETWORK, e)
} catch (e: SerializationException) {
    throw GameException(GameError.UNKNOWN, e)
}
