package com.tebakbola.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri

/** Isi halamannya ada di folder web/. */
const val PRIVACY_URL = "https://slwsport.blogspot.com/2026/12/blogger-kebijakan-privasi.html"

fun openLink(context: Context, url: String) {
    try {
        CustomTabsIntent.Builder().build().launchUrl(context, url.toUri())
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Tidak ada browser di perangkat ini.", Toast.LENGTH_LONG).show()
    }
}
