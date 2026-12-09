package com.seekerpulse.app.data

import com.seekerpulse.app.domain.DataSource
import com.seekerpulse.app.domain.TokenPoolMetrics
import org.json.JSONArray
import org.json.JSONObject

object GeckoParser {

    fun parseTrendingPools(jsonBody: String): List<TokenPoolMetrics> {
        val root = JSONObject(jsonBody)
        val dataArray = root.optJSONArray("data") ?: return emptyList()
        val includedTokens = buildIncludedTokenMap(root.optJSONArray("included"))

        val results = mutableListOf<TokenPoolMetrics>()
        for (i in 0 until dataArray.length()) {
            val poolObj = dataArray.optJSONObject(i) ?: continue
            parsePoolObject(poolObj, includedTokens)?.let { results += it }
        }
        return results
    }

    fun parseTokenResponse(jsonBody: String): TokenPoolMetrics? {
        val root = JSONObject(jsonBody)
        val dataObj = root.optJSONObject("data") ?: return null
        val attrs = dataObj.optJSONObject("attributes") ?: return null

        val mint = attrs.optString("address").ifBlank {
            stripSolanaPrefix(dataObj.optString("id"))
        }
        if (mint.isBlank()) return null

        val symbol = attrs.optString("symbol").ifBlank { mint.take(6) }.uppercase()
        val name = attrs.optString("name").ifBlank { symbol }
        val coingeckoCoinId = attrs.optString("coingecko_coin_id").takeIf { it.isNotBlank() && it != "null" }

        val topPool = selectDeepestPool(root.optJSONArray("included"))
        val topAttrs = topPool?.optJSONObject("attributes")
        val topRel = topPool?.optJSONObject("relationships")

        val priceUsd = attrs.optString("price_usd").toDoubleOrNull()
            ?: topAttrs?.optString("base_token_price_usd")?.toDoubleOrNull()
            ?: 0.0
        val fdvUsd = attrs.optString("fdv_usd").toDoubleOrNull()
            ?: topAttrs?.optString("fdv_usd")?.toDoubleOrNull()
            ?: 0.0
        val liquidityUsd = topAttrs?.optString("reserve_in_usd")?.toDoubleOrNull()
            ?: attrs.optString("total_reserve_in_usd").toDoubleOrNull()
            ?: 0.0
        val volume24h = topAttrs?.optJSONObject("volume_usd")?.optString("h24")?.toDoubleOrNull()
            ?: attrs.optJSONObject("volume_usd")?.optString("h24")?.toDoubleOrNull()
            ?: 0.0

        val priceChanges = topAttrs?.optJSONObject("price_change_percentage")
        val change1h = priceChanges?.optString("h1")?.toDoubleOrNull() ?: 0.0
        val change24h = priceChanges?.optString("h24")?.toDoubleOrNull() ?: 0.0

        val h24Tx = topAttrs?.optJSONObject("transactions")?.optJSONObject("h24")
        val buys24h = h24Tx?.optInt("buys", 0) ?: 0
        val sells24h = h24Tx?.optInt("sells", 0) ?: 0

        val dexId = topRel?.optJSONObject("dex")?.optJSONObject("data")?.optString("id")
            ?.ifBlank { "solana-dex" } ?: "solana-dex"
        val poolAddress = topAttrs?.optString("address").orEmpty()
        val pairName = topAttrs?.optString("name").orEmpty().ifBlank { "$symbol / SOL" }

        return TokenPoolMetrics(
            mintAddress = mint,
            symbol = symbol,
            name = name,
            pairName = pairName,
            dexId = dexId,
            poolAddress = poolAddress,
            priceUsd = priceUsd,
            fdvUsd = fdvUsd,
            liquidityUsd = liquidityUsd,
            volume24hUsd = volume24h,
            priceChange1hPct = change1h,
            priceChange24hPct = change24h,
            buys24h = buys24h,
            sells24h = sells24h,
            coingeckoCoinId = coingeckoCoinId,
            dataSource = DataSource.LIVE_COINGECKO,
        )
    }

    private fun parsePoolObject(
        poolObj: JSONObject,
        includedTokens: Map<String, IncludedTokenMeta>,
    ): TokenPoolMetrics? {
        val attrs = poolObj.optJSONObject("attributes") ?: return null
        val rels = poolObj.optJSONObject("relationships")

        val baseTokenId = rels?.optJSONObject("base_token")?.optJSONObject("data")?.optString("id").orEmpty()
        val mint = stripSolanaPrefix(baseTokenId)
        if (mint.isBlank()) return null

        val pairName = attrs.optString("name").ifBlank { "${mint.take(4)} / SOL" }
        val meta = includedTokens[baseTokenId]
        val inferredSymbol = pairName.substringBefore("/").trim().ifBlank { mint.take(6) }
        val symbol = meta?.symbol?.ifBlank { inferredSymbol } ?: inferredSymbol
        val name = meta?.name?.ifBlank { symbol } ?: symbol

        val dexId = rels?.optJSONObject("dex")?.optJSONObject("data")?.optString("id")
            ?.ifBlank { "solana-dex" } ?: "solana-dex"
        val priceUsd = attrs.optString("base_token_price_usd").toDoubleOrNull() ?: 0.0
        val fdvUsd = attrs.optString("fdv_usd").toDoubleOrNull()
            ?: attrs.optString("market_cap_usd").toDoubleOrNull()
            ?: 0.0
        val liquidityUsd = attrs.optString("reserve_in_usd").toDoubleOrNull() ?: 0.0
        val volume24h = attrs.optJSONObject("volume_usd")?.optString("h24")?.toDoubleOrNull() ?: 0.0

        val priceChanges = attrs.optJSONObject("price_change_percentage")
        val change1h = priceChanges?.optString("h1")?.toDoubleOrNull() ?: 0.0
        val change24h = priceChanges?.optString("h24")?.toDoubleOrNull() ?: 0.0

        val h24Tx = attrs.optJSONObject("transactions")?.optJSONObject("h24")
        val buys24h = h24Tx?.optInt("buys", 0) ?: 0
        val sells24h = h24Tx?.optInt("sells", 0) ?: 0

        return TokenPoolMetrics(
            mintAddress = mint,
            symbol = symbol.uppercase(),
            name = name,
            pairName = pairName,
            dexId = dexId,
            poolAddress = attrs.optString("address"),
            priceUsd = priceUsd,
            fdvUsd = fdvUsd,
            liquidityUsd = liquidityUsd,
            volume24hUsd = volume24h,
            priceChange1hPct = change1h,
            priceChange24hPct = change24h,
            buys24h = buys24h,
            sells24h = sells24h,
            coingeckoCoinId = meta?.coingeckoCoinId,
            dataSource = DataSource.LIVE_COINGECKO,
        )
    }

    private fun buildIncludedTokenMap(included: JSONArray?): Map<String, IncludedTokenMeta> {
        if (included == null) return emptyMap()
        val map = mutableMapOf<String, IncludedTokenMeta>()
        for (i in 0 until included.length()) {
            val item = included.optJSONObject(i) ?: continue
            if (item.optString("type") != "token") continue
            val id = item.optString("id")
            val attrs = item.optJSONObject("attributes") ?: continue
            val cgId = attrs.optString("coingecko_coin_id").takeIf { it.isNotBlank() && it != "null" }
            map[id] = IncludedTokenMeta(
                symbol = attrs.optString("symbol"),
                name = attrs.optString("name"),
                coingeckoCoinId = cgId,
            )
        }
        return map
    }

    private fun selectDeepestPool(included: JSONArray?): JSONObject? {
        if (included == null) return null
        var best: JSONObject? = null
        var bestReserve = -1.0
        for (i in 0 until included.length()) {
            val item = included.optJSONObject(i) ?: continue
            if (item.optString("type") != "pool") continue
            val reserve = item.optJSONObject("attributes")
                ?.optString("reserve_in_usd")
                ?.toDoubleOrNull()
                ?: 0.0
            if (reserve > bestReserve) {
                bestReserve = reserve
                best = item
            }
        }
        return best
    }

    private fun stripSolanaPrefix(id: String): String =
        id.removePrefix("solana_").trim()

    private data class IncludedTokenMeta(
        val symbol: String,
        val name: String,
        val coingeckoCoinId: String?,
    )
}
