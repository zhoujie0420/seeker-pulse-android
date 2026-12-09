package com.seekerpulse.app.data

import com.seekerpulse.app.domain.DataSource
import com.seekerpulse.app.domain.TokenPoolMetrics

object FallbackPools {
    const val BONK_MINT = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    const val JUP_MINT = "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN"
    const val WIF_MINT = "EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm"

    fun samplePools(): List<TokenPoolMetrics> = listOf(
        TokenPoolMetrics(
            mintAddress = BONK_MINT,
            symbol = "BONK",
            name = "Bonk",
            pairName = "BONK / SOL",
            dexId = "orca",
            poolAddress = "5zpyutJu9ee6jFymDGoK7F6S5Kczqtc9FomP3ueKuyA9",
            priceUsd = 0.00001884,
            fdvUsd = 1_658_359_840.0,
            liquidityUsd = 1_305_123.0,
            volume24hUsd = 545_749.0,
            priceChange1hPct = 0.52,
            priceChange24hPct = -2.27,
            buys24h = 4295,
            sells24h = 4207,
            coingeckoCoinId = "bonk",
            dataSource = DataSource.SNAPSHOT_FALLBACK,
        ),
        TokenPoolMetrics(
            mintAddress = JUP_MINT,
            symbol = "JUP",
            name = "Jupiter",
            pairName = "JUP / USDC",
            dexId = "meteora",
            poolAddress = "2QdhepnKRTLjjSqPL1PtKNwqrUkoLee5Gqs8bvZhRdMv",
            priceUsd = 0.8421,
            fdvUsd = 8_421_000_000.0,
            liquidityUsd = 4_850_000.0,
            volume24hUsd = 19_200_000.0,
            priceChange1hPct = 1.45,
            priceChange24hPct = 6.18,
            buys24h = 6820,
            sells24h = 6110,
            coingeckoCoinId = "jupiter-exchange-solana",
            dataSource = DataSource.SNAPSHOT_FALLBACK,
        ),
        TokenPoolMetrics(
            mintAddress = WIF_MINT,
            symbol = "WIF",
            name = "dogwifhat",
            pairName = "WIF / SOL",
            dexId = "raydium",
            poolAddress = "EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKkirfPm5eyMx",
            priceUsd = 1.42,
            fdvUsd = 1_418_000_000.0,
            liquidityUsd = 920_000.0,
            volume24hUsd = 11_800_000.0,
            priceChange1hPct = -4.2,
            priceChange24hPct = -14.8,
            buys24h = 3100,
            sells24h = 4450,
            coingeckoCoinId = "dogwifcoin",
            dataSource = DataSource.SNAPSHOT_FALLBACK,
        ),
        TokenPoolMetrics(
            mintAddress = "7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU",
            symbol = "SAMO-LT",
            name = "LongTail Micro Demo",
            pairName = "SAMO-LT / SOL",
            dexId = "pumpswap",
            poolAddress = "J7SLUMCEDcFBZiXsJs2LzxNMhsW7Na4ywKEVLqyVhqvi",
            priceUsd = 0.000243,
            fdvUsd = 233_240.0,
            liquidityUsd = 11_400.0,
            volume24hUsd = 890_500.0,
            priceChange1hPct = -28.4,
            priceChange24hPct = -64.2,
            buys24h = 390,
            sells24h = 1280,
            coingeckoCoinId = null,
            dataSource = DataSource.SNAPSHOT_FALLBACK,
        ),
    )

    fun findByMint(mint: String): TokenPoolMetrics? =
        samplePools().firstOrNull { it.mintAddress.equals(mint, ignoreCase = false) }
}
