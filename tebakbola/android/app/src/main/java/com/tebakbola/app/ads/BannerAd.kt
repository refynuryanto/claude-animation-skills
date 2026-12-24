package com.tebakbola.app.ads

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.tebakbola.app.BuildConfig

/** Banner adaptif. Tingginya dipesan sejak awal agar konten tidak melompat saat iklan muncul. */
@Composable
fun BannerAd(modifier: Modifier = Modifier) {
    if (LocalInspectionMode.current) return
    val context = LocalContext.current
    val width = LocalConfiguration.current.screenWidthDp
    @Suppress("DEPRECATION") // Penggantinya (Large...) memakan hingga 20% layar; versi ini lebih ringkas.
    val size = remember(width) { AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, width) }
    key(width) {
        AndroidView(
            modifier = modifier.fillMaxWidth().height(size.height.dp),
            factory = {
                AdView(it).apply {
                    setAdSize(size)
                    adUnitId = BuildConfig.ADMOB_BANNER_ID
                    loadAd(AdRequest.Builder().build())
                }
            },
            onRelease = AdView::destroy,
        )
    }
}
