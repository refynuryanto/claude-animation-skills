package com.tebakbola.app

import android.app.Application
import com.tebakbola.app.ads.AdManager
import com.tebakbola.app.core.ServerClock
import com.tebakbola.app.core.attempt
import com.tebakbola.app.data.SupabaseAuthRepository
import com.tebakbola.app.data.SupabaseGameRepository
import com.tebakbola.app.data.demo.DemoAuth
import com.tebakbola.app.data.demo.DemoGame
import com.tebakbola.app.domain.AuthRepository
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.push.fetchFcmToken
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TebakBolaApp : Application() {
    val container by lazy { AppContainer(this) }
}

/** Dependency injection manual: cukup untuk satu modul aplikasi. */
class AppContainer(private val app: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val supabase by lazy {
        createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY) {
            install(Auth)
            install(Postgrest)
        }
    }

    val clock = ServerClock()
    val auth: AuthRepository = if (BuildConfig.DEMO) DemoAuth() else SupabaseAuthRepository(supabase)
    val game: GameRepository =
        if (BuildConfig.DEMO) DemoGame(clock) else SupabaseGameRepository(supabase, clock)
    val ads = AdManager(app, scope)

    /** Gagal tidak masalah: dicoba lagi setiap aplikasi dibuka. */
    fun syncFcmToken() {
        scope.launch {
            val token = fetchFcmToken(app) ?: return@launch
            attempt({}) { game.setFcmToken(token) }
        }
    }
}
