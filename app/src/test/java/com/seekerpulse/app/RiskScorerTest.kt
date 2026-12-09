package com.seekerpulse.app

import com.seekerpulse.app.data.FallbackPools
import com.seekerpulse.app.data.GeckoParser
import com.seekerpulse.app.domain.DataSource
import com.seekerpulse.app.domain.MintExtractor
import com.seekerpulse.app.domain.RiskScorer
import com.seekerpulse.app.domain.RiskTier
import com.seekerpulse.app.domain.TokenPoolMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskScorerTest {

    @Test
    fun `safe deep liquidity pool scores below 30 and returns SAFE`() {
        val safeToken = TokenPoolMetrics(
            mintAddress = FallbackPools.BONK_MINT,
            symbol = "BONK",
            name = "Bonk",
            pairName = "BONK / SOL",
            dexId = "orca",
            poolAddress = "5zpyutJu9ee6jFymDGoK7F6S5Kczqtc9FomP3ueKuyA9",
            priceUsd = 0.00001884,
            fdvUsd = 1_658_000_000.0,
            liquidityUsd = 1_300_000.0,
            volume24hUsd = 545_000.0,
            priceChange1hPct = 0.5,
            priceChange24hPct = -2.2,
            buys24h = 4300,
            sells24h = 4200,
        )

        val assessment = RiskScorer.assess(safeToken)
        assertTrue("Expected score in 0..29, was ${assessment.score}", assessment.score in 0..29)
        assertEquals(RiskTier.SAFE, assessment.tier)
        assertTrue(assessment.findings.isNotEmpty())
    }

    @Test
    fun `moderate liquidity and elevated swing returns WATCH tier`() {
        val watchToken = TokenPoolMetrics(
            mintAddress = FallbackPools.WIF_MINT,
            symbol = "WATCHER",
            name = "Watcher",
            pairName = "WATCHER / SOL",
            dexId = "raydium",
            poolAddress = "EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKkirfPm5eyMx",
            priceUsd = 0.14,
            fdvUsd = 1_200_000.0,
            liquidityUsd = 42_000.0, // +24
            volume24hUsd = 600_000.0, // 0.5x churn (+0)
            priceChange1hPct = 4.0,
            priceChange24hPct = 28.0, // +15
            buys24h = 450,
            sells24h = 430, // balanced (+0)
        )

        val assessment = RiskScorer.assess(watchToken)
        assertEquals(39, assessment.score)
        assertEquals(RiskTier.WATCH, assessment.tier)
    }

    @Test
    fun `thin liquidity high churn severe volatility and sell pressure hits HIGH_RISK bounded at 100`() {
        val dangerousToken = TokenPoolMetrics(
            mintAddress = "7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU",
            symbol = "RUGX",
            name = "RugX",
            pairName = "RUGX / SOL",
            dexId = "pumpswap",
            poolAddress = "J7SLUMCEDcFBZiXsJs2LzxNMhsW7Na4ywKEVLqyVhqvi",
            priceUsd = 0.00012,
            fdvUsd = 100_000.0,
            liquidityUsd = 4_200.0, // +35
            volume24hUsd = 650_000.0, // 6.5x churn (+25)
            priceChange1hPct = -34.0,
            priceChange24hPct = -78.0, // +25
            buys24h = 120,
            sells24h = 880, // 12% buys (+15)
        )

        val assessment = RiskScorer.assess(dangerousToken)
        assertEquals(100, assessment.score)
        assertEquals(RiskTier.HIGH_RISK, assessment.tier)
        assertTrue(assessment.findings.any { it.contains("liquidity", ignoreCase = true) })
        assertTrue(assessment.findings.any { it.contains("churn", ignoreCase = true) })
        assertTrue(assessment.findings.any { it.contains("swing", ignoreCase = true) })
        assertTrue(assessment.findings.any { it.contains("sell-side", ignoreCase = true) })
    }

    @Test
    fun `mint extractor parses raw mints, URLs, and share sheet messages`() {
        assertEquals(
            FallbackPools.BONK_MINT,
            MintExtractor.extractSolanaMint(FallbackPools.BONK_MINT),
        )
        assertEquals(
            FallbackPools.JUP_MINT,
            MintExtractor.extractSolanaMint("https://dexscreener.com/solana/${FallbackPools.JUP_MINT}"),
        )
        assertEquals(
            FallbackPools.WIF_MINT,
            MintExtractor.extractSolanaMint("https://solscan.io/token/${FallbackPools.WIF_MINT}?cluster=mainnet"),
        )
        assertEquals(
            FallbackPools.BONK_MINT,
            MintExtractor.extractSolanaMint("Check out BONK token ${FallbackPools.BONK_MINT} on Seeker!"),
        )
        assertNull(MintExtractor.extractSolanaMint("not a valid address"))
        assertNull(MintExtractor.extractSolanaMint("   "))
    }

    @Test
    fun `gecko parser extracts trending pools from GeckoTerminal v2 JSON`() {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "solana_J7SLUMCEDcFBZiXsJs2LzxNMhsW7Na4ywKEVLqyVhqvi",
                  "type": "pool",
                  "attributes": {
                    "address": "J7SLUMCEDcFBZiXsJs2LzxNMhsW7Na4ywKEVLqyVhqvi",
                    "name": "LIANG / SOL",
                    "base_token_price_usd": "0.000243",
                    "fdv_usd": "233240.36",
                    "reserve_in_usd": "36327.89",
                    "price_change_percentage": { "h1": "-2.46", "h24": "2.23" },
                    "volume_usd": { "h24": "1863169.88" },
                    "transactions": { "h24": { "buys": 17965, "sells": 16553 } }
                  },
                  "relationships": {
                    "base_token": { "data": { "id": "solana_h649hRTwuLGWh68BzEq8EZqburVdLoiX8ckRcV3pump", "type": "token" } },
                    "dex": { "data": { "id": "pumpswap", "type": "dex" } }
                  }
                }
              ],
              "included": [
                {
                  "id": "solana_h649hRTwuLGWh68BzEq8EZqburVdLoiX8ckRcV3pump",
                  "type": "token",
                  "attributes": {
                    "symbol": "LIANG",
                    "name": "Liang Coin",
                    "coingecko_coin_id": null
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = GeckoParser.parseTrendingPools(sampleJson)
        assertEquals(1, parsed.size)
        val pool = parsed.first()
        assertEquals("h649hRTwuLGWh68BzEq8EZqburVdLoiX8ckRcV3pump", pool.mintAddress)
        assertEquals("LIANG", pool.symbol)
        assertEquals("pumpswap", pool.dexId)
        assertEquals(36327.89, pool.liquidityUsd, 0.01)
        assertEquals(DataSource.LIVE_COINGECKO, pool.dataSource)

        val assessment = RiskScorer.assess(pool)
        assertTrue(assessment.score in 0..100)
    }

    @Test
    fun `gecko parser extracts single token with deepest included pool`() {
        val tokenJson = """
            {
              "data": {
                "id": "solana_${FallbackPools.BONK_MINT}",
                "type": "token",
                "attributes": {
                  "address": "${FallbackPools.BONK_MINT}",
                  "name": "Bonk",
                  "symbol": "Bonk",
                  "coingecko_coin_id": "bonk",
                  "price_usd": "0.00000188",
                  "fdv_usd": "165835984.0",
                  "total_reserve_in_usd": "1305123.0",
                  "volume_usd": { "h24": "545749.0" }
                }
              },
              "included": [
                {
                  "id": "solana_pool_small",
                  "type": "pool",
                  "attributes": {
                    "address": "poolSmall",
                    "name": "Bonk / USDC",
                    "reserve_in_usd": "12000.0",
                    "volume_usd": { "h24": "4000.0" },
                    "price_change_percentage": { "h1": "0.1", "h24": "-1.0" },
                    "transactions": { "h24": { "buys": 10, "sells": 12 } }
                  },
                  "relationships": { "dex": { "data": { "id": "raydium", "type": "dex" } } }
                },
                {
                  "id": "solana_pool_deep",
                  "type": "pool",
                  "attributes": {
                    "address": "poolDeep",
                    "name": "Bonk / SOL",
                    "reserve_in_usd": "183570.8",
                    "volume_usd": { "h24": "248298.1" },
                    "price_change_percentage": { "h1": "0.52", "h24": "-2.27" },
                    "transactions": { "h24": { "buys": 4295, "sells": 4207 } }
                  },
                  "relationships": { "dex": { "data": { "id": "orca", "type": "dex" } } }
                }
              ]
            }
        """.trimIndent()

        val parsed = GeckoParser.parseTokenResponse(tokenJson)
        assertNotNull(parsed)
        assertEquals("BONK", parsed!!.symbol)
        assertEquals("orca", parsed.dexId)
        assertEquals(183570.8, parsed.liquidityUsd, 0.1)
        assertEquals("bonk", parsed.coingeckoCoinId)
    }

    @Test
    fun `risk receipt includes symbol mint score and chain`() {
        val token = FallbackPools.samplePools().first()
        val assessment = RiskScorer.assess(token)
        val receipt = MainViewModel.buildRiskReceipt(token, assessment, "solana:devnet")
        assertTrue(receipt.contains(token.symbol))
        assertTrue(receipt.contains(token.mintAddress))
        assertTrue(receipt.contains("${assessment.score}/100"))
        assertTrue(receipt.contains("solana:devnet"))
    }
}
