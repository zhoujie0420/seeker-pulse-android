package com.seekerpulse.app.data

import com.seekerpulse.app.BuildConfig
import com.seekerpulse.app.domain.TokenPoolMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class PoolsFetchResult(
    val pools: List<TokenPoolMetrics>,
    val isLive: Boolean,
    val statusNote: String,
)

data class TokenScanResult(
    val token: TokenPoolMetrics?,
    val isLive: Boolean,
    val statusNote: String,
)

class CoinGeckoClient(
    private val baseUrlOverride: String = BuildConfig.COINGECKO_PROXY_URL,
) {
    private val effectiveBaseUrl: String = baseUrlOverride
        .trim()
        .trimEnd('/')
        .ifBlank { DEFAULT_GECKOTERMINAL_BASE_URL }

    suspend fun fetchTrendingSolanaPools(): PoolsFetchResult = withContext(Dispatchers.IO) {
        val endpoint = "$effectiveBaseUrl/networks/solana/trending_pools?include=base_token,dex&page=1"
        runCatching {
            val body = httpGet(endpoint)
            val pools = GeckoParser.parseTrendingPools(body)
            require(pools.isNotEmpty()) { "Empty trending pools payload" }
            PoolsFetchResult(
                pools = pools,
                isLive = true,
                statusNote = "Synced ${pools.size} live Solana pools via CoinGecko/GeckoTerminal",
            )
        }.getOrElse { err ->
            val fallback = FallbackPools.samplePools()
            PoolsFetchResult(
                pools = fallback,
                isLive = false,
                statusNote = "Offline/rate-limited (${err.message ?: "network error"}) — showing SNAPSHOT FALLBACK",
            )
        }
    }

    suspend fun fetchTokenByMint(mint: String): TokenScanResult = withContext(Dispatchers.IO) {
        val encodedMint = URLEncoder.encode(mint.trim(), "UTF-8")
        val endpoint = "$effectiveBaseUrl/networks/solana/tokens/$encodedMint?include=top_pools"
        runCatching {
            val body = httpGet(endpoint)
            val parsed = GeckoParser.parseTokenResponse(body)
                ?: throw IllegalStateException("Token not found in GeckoTerminal")
            TokenScanResult(
                token = parsed,
                isLive = true,
                statusNote = "Live CoinGecko/GeckoTerminal scan for ${parsed.symbol}",
            )
        }.getOrElse { err ->
            val fallbackMatch = FallbackPools.findByMint(mint.trim())
            if (fallbackMatch != null) {
                TokenScanResult(
                    token = fallbackMatch,
                    isLive = false,
                    statusNote = "Using SNAPSHOT FALLBACK for ${fallbackMatch.symbol} (${err.message ?: "offline"})",
                )
            } else {
                TokenScanResult(
                    token = null,
                    isLive = false,
                    statusNote = "Scan failed for ${mint.take(6)}…: ${err.message ?: "unable to reach CoinGecko API"}",
                )
            }
        }
    }

    private fun httpGet(urlString: String): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SeekerPulse-Android/1.0")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            BufferedReader(InputStreamReader(connection.inputStream)).use { reader ->
                reader.readText()
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val DEFAULT_GECKOTERMINAL_BASE_URL = "https://api.geckoterminal.com/api/v2"
    }
}
