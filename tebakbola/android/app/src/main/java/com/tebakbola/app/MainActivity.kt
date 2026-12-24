package com.tebakbola.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tebakbola.app.ui.OnPitch
import com.tebakbola.app.ui.RootScreen
import com.tebakbola.app.ui.components.CenteredMessage
import com.tebakbola.app.ui.theme.TebakBolaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            TebakBolaTheme {
                if (BuildConfig.SUPABASE_URL.isBlank() && !BuildConfig.DEMO) {
                    OnPitch {
                        CenteredMessage("Isi SUPABASE_URL dan SUPABASE_KEY di local.properties, lalu build ulang.")
                    }
                } else {
                    RootScreen((application as TebakBolaApp).container)
                }
            }
        }
    }
}
