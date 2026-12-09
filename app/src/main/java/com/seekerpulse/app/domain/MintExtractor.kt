package com.seekerpulse.app.domain

object MintExtractor {
    private val BASE58_CANDIDATE_REGEX = Regex("\\b[1-9A-HJ-NP-Za-km-z]{32,44}\\b")
    private val PATH_TOKEN_REGEX = Regex(
        "(?:tokens?|solana|pools?|address)/([1-9A-HJ-NP-Za-km-z]{32,44})",
        RegexOption.IGNORE_CASE,
    )

    fun extractSolanaMint(rawInput: String?): String? {
        if (rawInput.isNullOrBlank()) return null
        val trimmed = rawInput.trim()

        // Prefer explicit URL path capture when sharing Dexscreener/GeckoTerminal/Solscan URLs
        PATH_TOKEN_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { candidate ->
            if (isLikelySolanaAddress(candidate)) return candidate
        }

        // Fall back to any standalone Base58 address in shared text or raw input
        val matches = BASE58_CANDIDATE_REGEX.findAll(trimmed)
        for (match in matches) {
            val candidate = match.value
            if (isLikelySolanaAddress(candidate)) {
                return candidate
            }
        }
        return null
    }

    fun isLikelySolanaAddress(value: String): Boolean {
        if (value.length !in 32..44) return false
        return value.all { ch ->
            ch in '1'..'9' ||
                ch in 'A'..'H' ||
                ch in 'J'..'N' ||
                ch in 'P'..'Z' ||
                ch in 'a'..'k' ||
                ch in 'm'..'z'
        }
    }
}
