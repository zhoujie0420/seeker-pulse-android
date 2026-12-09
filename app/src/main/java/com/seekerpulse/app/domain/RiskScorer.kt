package com.seekerpulse.app.domain

import kotlin.math.abs
import kotlin.math.roundToInt

enum class DataSource(val badgeLabel: String) {
    LIVE_COINGECKO("LIVE COINGECKO"),
    SNAPSHOT_FALLBACK("SNAPSHOT FALLBACK"),
}

enum class RiskTier(val label: String) {
    SAFE("SAFE"),
    WATCH("WATCH"),
    HIGH_RISK("HIGH RISK"),
}

data class TokenPoolMetrics(
    val mintAddress: String,
    val symbol: String,
    val name: String,
    val pairName: String,
    val dexId: String,
    val poolAddress: String,
    val priceUsd: Double,
    val fdvUsd: Double,
    val liquidityUsd: Double,
    val volume24hUsd: Double,
    val priceChange1hPct: Double,
    val priceChange24hPct: Double,
    val buys24h: Int,
    val sells24h: Int,
    val coingeckoCoinId: String? = null,
    val dataSource: DataSource = DataSource.LIVE_COINGECKO,
)

data class RiskAssessment(
    val score: Int,
    val tier: RiskTier,
    val findings: List<String>,
    val summary: String,
)

object RiskScorer {

    fun assess(metrics: TokenPoolMetrics): RiskAssessment {
        var score = 0
        val findings = mutableListOf<String>()

        // 1. Liquidity depth (USD) — up to 35 points
        when {
            metrics.liquidityUsd < 15_000.0 -> {
                score += 35
                findings += "Critically thin liquidity (${formatCompactUsd(metrics.liquidityUsd)}) — severe slippage & rug risk"
            }
            metrics.liquidityUsd < 50_000.0 -> {
                score += 24
                findings += "Shallow pool liquidity (${formatCompactUsd(metrics.liquidityUsd)}) — elevated exit slippage"
            }
            metrics.liquidityUsd < 200_000.0 -> {
                score += 12
                findings += "Moderate liquidity (${formatCompactUsd(metrics.liquidityUsd)}) — monitor depth before sizing"
            }
        }

        // 2. 24h Volume-to-FDV churn — up to 25 points
        if (metrics.fdvUsd > 0.0) {
            val churn = metrics.volume24hUsd / metrics.fdvUsd
            when {
                churn > 2.5 -> {
                    score += 25
                    findings += "Extreme 24h volume/FDV churn (${formatRatio(churn)}) — speculative spike or wash trading"
                }
                churn > 1.0 -> {
                    score += 14
                    findings += "Elevated 24h volume/FDV churn (${formatRatio(churn)}) — rapid turnover"
                }
            }
        } else if (metrics.volume24hUsd > 0.0) {
            score += 15
            findings += "Missing FDV metadata — unverified fully diluted valuation"
        }

        // 3. Price swing volatility (1h and 24h) — up to 25 points
        val abs1h = abs(metrics.priceChange1hPct)
        val abs24h = abs(metrics.priceChange24hPct)
        when {
            abs24h >= 60.0 || abs1h >= 25.0 -> {
                score += 25
                findings += "Severe price swing (${formatPct(metrics.priceChange24hPct)} 24h / ${formatPct(metrics.priceChange1hPct)} 1h)"
            }
            abs24h >= 25.0 || abs1h >= 10.0 -> {
                score += 15
                findings += "High intraday volatility (${formatPct(metrics.priceChange24hPct)} 24h)"
            }
            abs24h >= 10.0 -> {
                score += 7
                findings += "Moderate 24h price swing (${formatPct(metrics.priceChange24hPct)})"
            }
        }

        // 4. Buy/Sell pressure imbalance — up to 15 points
        val totalTrades = metrics.buys24h + metrics.sells24h
        if (totalTrades < 25) {
            score += 10
            findings += "Low 24h trade count ($totalTrades txns) — thin order flow"
        } else {
            val buyRatio = metrics.buys24h.toDouble() / totalTrades.toDouble()
            val buyPct = (buyRatio * 100.0).roundToInt()
            when {
                buyRatio < 0.30 -> {
                    score += 15
                    findings += "Heavy sell-side pressure ($buyPct% buys vs ${100 - buyPct}% sells)"
                }
                buyRatio > 0.78 -> {
                    score += 12
                    findings += "One-sided buy skew ($buyPct% buys) — watch for sudden reversal or sell friction"
                }
                buyRatio < 0.40 || buyRatio > 0.68 -> {
                    score += 5
                    findings += "Noticeable order-flow imbalance ($buyPct% buys in 24h)"
                }
            }
        }

        val boundedScore = score.coerceIn(0, 100)
        val tier = when {
            boundedScore >= 60 -> RiskTier.HIGH_RISK
            boundedScore >= 30 -> RiskTier.WATCH
            else -> RiskTier.SAFE
        }

        if (findings.isEmpty()) {
            findings += "Deep liquidity, contained volatility, and balanced 24h buy/sell order flow."
        }

        val summary = when (tier) {
            RiskTier.HIGH_RISK -> "High risk detected (${boundedScore}/100): exercise caution on mobile swaps."
            RiskTier.WATCH -> "Moderate risk (${boundedScore}/100): verify pool depth and slippage before trading."
            RiskTier.SAFE -> "Low structural risk (${boundedScore}/100): healthy pool metrics."
        }

        return RiskAssessment(
            score = boundedScore,
            tier = tier,
            findings = findings,
            summary = summary,
        )
    }

    fun formatCompactUsd(value: Double): String {
        val absVal = abs(value)
        return when {
            absVal >= 1_000_000_000 -> String.format("$%.2fB", value / 1_000_000_000.0)
            absVal >= 1_000_000 -> String.format("$%.2fM", value / 1_000_000.0)
            absVal >= 1_000 -> String.format("$%.1fK", value / 1_000.0)
            else -> String.format("$%.0f", value)
        }
    }

    fun formatPriceUsd(price: Double): String = when {
        price <= 0.0 -> "$0.00"
        price >= 1.0 -> String.format("$%.4f", price)
        price >= 0.01 -> String.format("$%.5f", price)
        price >= 0.0001 -> String.format("$%.6f", price)
        else -> String.format("$%.8f", price)
    }

    fun formatPct(pct: Double): String {
        val sign = if (pct > 0.0) "+" else ""
        return "$sign${String.format("%.2f", pct)}%"
    }

    private fun formatRatio(ratio: Double): String = String.format("%.2fx", ratio)
}
