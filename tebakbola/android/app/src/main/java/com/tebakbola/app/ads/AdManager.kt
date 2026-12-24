package com.tebakbola.app.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewarded.ServerSideVerificationOptions
import com.tebakbola.app.BuildConfig
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.RewardPurpose
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Menyimpan satu rewarded dan satu interstitial siap tayang. Semua akses dari main thread. */
class AdManager(private val context: Context, private val scope: CoroutineScope) {
    private var rewarded: RewardedAd? = null
    private var interstitial: InterstitialAd? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            withContext(Dispatchers.IO) { MobileAds.initialize(context) }
            loadRewarded()
            loadInterstitial()
        }
    }

    private fun loadRewarded(attempt: Int = 0) {
        RewardedAd.load(context, BuildConfig.ADMOB_REWARDED_ID, AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewarded = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) = retry(attempt) { loadRewarded(it) }
            })
    }

    private fun loadInterstitial(attempt: Int = 0) {
        InterstitialAd.load(context, BuildConfig.ADMOB_INTERSTITIAL_ID, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) = retry(attempt) { loadInterstitial(it) }
            })
    }

    /** Coba lagi dengan jeda 10, 20, 40 ... maksimal 320 detik. */
    private fun retry(attempt: Int, load: (Int) -> Unit) {
        scope.launch {
            delay((10 shl attempt.coerceAtMost(5)).seconds)
            load(attempt + 1)
        }
    }

    fun gate(activity: Activity, userId: String): AdGate = object : AdGate {
        override val rewardedReady get() = rewarded != null

        override suspend fun watchRewarded(purpose: RewardPurpose, targetId: String): Boolean {
            val ad = rewarded ?: return false
            rewarded = null
            // Diteruskan Google ke Edge Function admob-ssv. Hanya karakter yang tak perlu di-encode.
            ad.setServerSideVerificationOptions(
                ServerSideVerificationOptions.Builder()
                    .setUserId(userId)
                    .setCustomData("${purpose.name}.$targetId")
                    .build(),
            )
            var earned = false
            return suspendCancellableCoroutine { continuation ->
                ad.fullScreenContentCallback = onClosed {
                    loadRewarded()
                    if (continuation.isActive) continuation.resume(earned)
                }
                ad.show(activity) { earned = true }
            }
        }

        override suspend fun showInterstitial() {
            val ad = interstitial ?: return
            interstitial = null
            suspendCancellableCoroutine { continuation ->
                ad.fullScreenContentCallback = onClosed {
                    loadInterstitial()
                    if (continuation.isActive) continuation.resume(Unit)
                }
                ad.show(activity)
            }
        }
    }

    private fun onClosed(block: () -> Unit) = object : FullScreenContentCallback() {
        override fun onAdDismissedFullScreenContent() = block()
        override fun onAdFailedToShowFullScreenContent(error: AdError) = block()
    }
}
