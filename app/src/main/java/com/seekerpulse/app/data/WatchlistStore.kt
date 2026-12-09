package com.seekerpulse.app.data

import android.content.Context
import com.seekerpulse.app.domain.DataSource
import com.seekerpulse.app.domain.RiskAssessment
import com.seekerpulse.app.domain.RiskTier
import com.seekerpulse.app.domain.TokenPoolMetrics

data class PinnedWatchlistItem(
    val mintAddress: String,
    val symbol: String,
    val pairName: String,
    val priceUsd: Double,
    val priceChange24hPct: Double,
    val riskScore: Int,
    val riskTier: RiskTier,
    val sourceBadge: String,
)

class WatchlistStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savePinned(metrics: TokenPoolMetrics, assessment: RiskAssessment) {
        prefs.edit()
            .putString(KEY_MINT, metrics.mintAddress)
            .putString(KEY_SYMBOL, metrics.symbol)
            .putString(KEY_PAIR, metrics.pairName)
            .putString(KEY_PRICE, metrics.priceUsd.toString())
            .putString(KEY_CHANGE_24H, metrics.priceChange24hPct.toString())
            .putInt(KEY_RISK_SCORE, assessment.score)
            .putString(KEY_RISK_TIER, assessment.tier.name)
            .putString(KEY_SOURCE_BADGE, metrics.dataSource.badgeLabel)
            .apply()
    }

    fun getPinned(): PinnedWatchlistItem {
        val mint = prefs.getString(KEY_MINT, null)
        if (mint.isNullOrBlank()) {
            val defaultToken = FallbackPools.samplePools().first()
            return PinnedWatchlistItem(
                mintAddress = defaultToken.mintAddress,
                symbol = defaultToken.symbol,
                pairName = defaultToken.pairName,
                priceUsd = defaultToken.priceUsd,
                priceChange24hPct = defaultToken.priceChange24hPct,
                riskScore = 12,
                riskTier = RiskTier.SAFE,
                sourceBadge = DataSource.SNAPSHOT_FALLBACK.badgeLabel,
            )
        }
        val tierName = prefs.getString(KEY_RISK_TIER, RiskTier.WATCH.name) ?: RiskTier.WATCH.name
        val tier = runCatching { RiskTier.valueOf(tierName) }.getOrDefault(RiskTier.WATCH)
        return PinnedWatchlistItem(
            mintAddress = mint,
            symbol = prefs.getString(KEY_SYMBOL, "SOL") ?: "SOL",
            pairName = prefs.getString(KEY_PAIR, "SOL / USDC") ?: "SOL / USDC",
            priceUsd = prefs.getString(KEY_PRICE, "0.0")?.toDoubleOrNull() ?: 0.0,
            priceChange24hPct = prefs.getString(KEY_CHANGE_24H, "0.0")?.toDoubleOrNull() ?: 0.0,
            riskScore = prefs.getInt(KEY_RISK_SCORE, 0),
            riskTier = tier,
            sourceBadge = prefs.getString(KEY_SOURCE_BADGE, DataSource.LIVE_COINGECKO.badgeLabel)
                ?: DataSource.LIVE_COINGECKO.badgeLabel,
        )
    }

    companion object {
        private const val PREFS_NAME = "seeker_pulse_watchlist"
        private const val KEY_MINT = "mint"
        private const val KEY_SYMBOL = "symbol"
        private const val KEY_PAIR = "pair"
        private const val KEY_PRICE = "price"
        private const val KEY_CHANGE_24H = "change_24h"
        private const val KEY_RISK_SCORE = "risk_score"
        private const val KEY_RISK_TIER = "risk_tier"
        private const val KEY_SOURCE_BADGE = "source_badge"
    }
}
