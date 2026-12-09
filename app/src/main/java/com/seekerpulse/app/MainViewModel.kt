package com.seekerpulse.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.funkatronics.encoders.Base58
import com.seekerpulse.app.data.CoinGeckoClient
import com.seekerpulse.app.data.FallbackPools
import com.seekerpulse.app.data.WatchlistStore
import com.seekerpulse.app.domain.DataSource
import com.seekerpulse.app.domain.MintExtractor
import com.seekerpulse.app.domain.RiskAssessment
import com.seekerpulse.app.domain.RiskScorer
import com.seekerpulse.app.domain.RiskTier
import com.seekerpulse.app.domain.TokenPoolMetrics
import com.seekerpulse.app.hardware.HapticAlertManager
import com.seekerpulse.app.hardware.RiskNotificationHelper
import com.seekerpulse.app.widget.SeekerPulseWidget
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PoolListEntry(
    val metrics: TokenPoolMetrics,
    val assessment: RiskAssessment,
)

data class SeekerPulseUiState(
    val chain: String = CHAIN_DEVNET,
    val walletAddress: String? = null,
    val isWalletLoading: Boolean = false,
    val walletMessage: String? = null,
    val signedReceiptText: String? = null,
    val signedReceiptSignature: String? = null,
    val queryInput: String = "",
    val isMarketLoading: Boolean = false,
    val dataSource: DataSource = DataSource.SNAPSHOT_FALLBACK,
    val marketStatus: String = "Loading Solana pools from CoinGecko API…",
    val selectedToken: TokenPoolMetrics = FallbackPools.samplePools().first(),
    val selectedAssessment: RiskAssessment = RiskScorer.assess(FallbackPools.samplePools().first()),
    val trendingPools: List<PoolListEntry> = FallbackPools.samplePools().map {
        PoolListEntry(it, RiskScorer.assess(it))
    },
    val hardwareStatus: String? = null,
) {
    companion object {
        const val CHAIN_DEVNET = "solana:devnet"
        const val CHAIN_MAINNET = "solana:mainnet"
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val dialogs = SeekerConnectDialogState()

    private val coinGeckoClient = CoinGeckoClient()
    private val watchlistStore = WatchlistStore(application)
    private val haptics = HapticAlertManager(application)
    private val seekerLink = MwaSeekerLink(application)
    private val authCache = SharedPreferencesAuthorizationCache(application)

    private var seekerConnect: SeekerConnect<ComponentActivity> = createSeekerConnect(SeekerPulseUiState.CHAIN_DEVNET)
    private var authCollectorJob: Job? = null

    private val _uiState = MutableStateFlow(SeekerPulseUiState())
    val uiState: StateFlow<SeekerPulseUiState> = _uiState.asStateFlow()

    init {
        RiskNotificationHelper.ensureChannel(application)
        attachSeekerConnectObserver(seekerConnect)
        viewModelScope.launch { seekerConnect.restore() }
        refreshTrendingPools()
    }

    private fun createSeekerConnect(chain: String): SeekerConnect<ComponentActivity> =
        SeekerConnect(
            SeekerConnectConfig(
                identity = DappIdentity(
                    name = "SeekerPulse",
                    uri = "https://seekerpulse.app",
                    icon = "favicon.ico",
                ),
                chain = chain,
            ),
            seekerLink,
            authCache,
            dialogs,
        )

    private fun attachSeekerConnectObserver(client: SeekerConnect<ComponentActivity>) {
        authCollectorJob?.cancel()
        authCollectorJob = client.authorization
            .onEach { authorization ->
                _uiState.update {
                    it.copy(walletAddress = authorization?.accounts?.firstOrNull()?.address)
                }
            }
            .launchIn(viewModelScope)
    }

    fun switchChain(newChain: String) {
        if (_uiState.value.chain == newChain) return
        viewModelScope.launch {
            runCatching { seekerConnect.disconnect() }
            seekerConnect = createSeekerConnect(newChain)
            attachSeekerConnectObserver(seekerConnect)
            _uiState.update {
                it.copy(
                    chain = newChain,
                    walletAddress = null,
                    signedReceiptSignature = null,
                    signedReceiptText = null,
                    walletMessage = "Switched network to $newChain",
                )
            }
        }
    }

    fun updateQueryInput(value: String) {
        _uiState.update { it.copy(queryInput = value) }
    }

    fun refreshTrendingPools() {
        viewModelScope.launch {
            _uiState.update { it.copy(isMarketLoading = true) }
            val result = coinGeckoClient.fetchTrendingSolanaPools()
            val entries = result.pools.map { PoolListEntry(it, RiskScorer.assess(it)) }
            val topEntry = entries.firstOrNull()
            _uiState.update { state ->
                val keepCurrent = state.selectedToken.mintAddress in entries.map { it.metrics.mintAddress }
                val updatedSelected = if (keepCurrent) {
                    entries.first { it.metrics.mintAddress == state.selectedToken.mintAddress }
                } else {
                    topEntry ?: PoolListEntry(state.selectedToken, state.selectedAssessment)
                }
                state.copy(
                    isMarketLoading = false,
                    dataSource = if (result.isLive) DataSource.LIVE_COINGECKO else DataSource.SNAPSHOT_FALLBACK,
                    marketStatus = result.statusNote,
                    trendingPools = entries,
                    selectedToken = updatedSelected.metrics,
                    selectedAssessment = updatedSelected.assessment,
                )
            }
        }
    }

    fun selectPool(entry: PoolListEntry) {
        _uiState.update {
            it.copy(
                selectedToken = entry.metrics,
                selectedAssessment = entry.assessment,
                signedReceiptSignature = null,
                signedReceiptText = null,
            )
        }
        if (entry.assessment.tier == RiskTier.HIGH_RISK) {
            haptics.triggerHighRiskPattern()
        }
    }

    fun scanInputOrSharedText(rawInput: String) {
        val extractedMint = MintExtractor.extractSolanaMint(rawInput)
        if (extractedMint == null) {
            _uiState.update {
                it.copy(
                    queryInput = rawInput,
                    marketStatus = "Could not find a valid Solana mint address in \"$rawInput\"",
                )
            }
            return
        }

        _uiState.update { it.copy(queryInput = extractedMint, isMarketLoading = true) }
        viewModelScope.launch {
            val scan = coinGeckoClient.fetchTokenByMint(extractedMint)
            val token = scan.token
            if (token != null) {
                val assessment = RiskScorer.assess(token)
                _uiState.update {
                    it.copy(
                        isMarketLoading = false,
                        dataSource = if (scan.isLive) DataSource.LIVE_COINGECKO else DataSource.SNAPSHOT_FALLBACK,
                        marketStatus = scan.statusNote,
                        selectedToken = token,
                        selectedAssessment = assessment,
                        signedReceiptSignature = null,
                        signedReceiptText = null,
                    )
                }
                if (assessment.tier == RiskTier.HIGH_RISK) {
                    haptics.triggerHighRiskPattern()
                } else {
                    haptics.triggerWatchAlert()
                }
            } else {
                _uiState.update {
                    it.copy(
                        isMarketLoading = false,
                        marketStatus = scan.statusNote,
                    )
                }
            }
        }
    }

    fun pinSelectedToWidget() {
        val state = _uiState.value
        val app = getApplication<Application>()
        watchlistStore.savePinned(state.selectedToken, state.selectedAssessment)
        SeekerPulseWidget.updateAllWidgets(app)
        haptics.triggerWatchAlert()
        _uiState.update {
            it.copy(hardwareStatus = "Pinned ${state.selectedToken.symbol} to SeekerPulse home-screen widget.")
        }
    }

    fun triggerLocalRiskAlert(): Boolean {
        val app = getApplication<Application>()
        val state = _uiState.value
        if (!RiskNotificationHelper.hasNotificationPermission(app)) {
            return false
        }
        if (state.selectedAssessment.tier == RiskTier.HIGH_RISK) {
            haptics.triggerHighRiskPattern()
        } else {
            haptics.triggerWatchAlert()
        }
        val posted = RiskNotificationHelper.postRiskAlert(app, state.selectedToken, state.selectedAssessment)
        _uiState.update {
            it.copy(
                hardwareStatus = if (posted) {
                    "Local risk push alert sent for ${state.selectedToken.symbol} (${state.selectedAssessment.score}/100)."
                } else {
                    "Notification permission required to post alert."
                },
            )
        }
        return posted
    }

    fun notifyPermissionResult(granted: Boolean) {
        if (granted) {
            triggerLocalRiskAlert()
        } else {
            _uiState.update {
                it.copy(hardwareStatus = "Notification permission denied — haptic alert still active.")
            }
        }
    }

    fun connect(host: ComponentActivity) = host.lifecycleScope.launch {
        performWalletAction {
            seekerConnect.connect(host)
            "Connected to Seeker wallet on ${_uiState.value.chain}"
        }
    }

    fun signRiskReceipt(host: ComponentActivity) = host.lifecycleScope.launch {
        performWalletAction {
            val state = _uiState.value
            val address = checkNotNull(state.walletAddress) { "Connect wallet first" }
            val receipt = buildRiskReceipt(state.selectedToken, state.selectedAssessment, state.chain)
            val signatureBytes = seekerConnect.signMessages(
                host = host,
                addresses = listOf(address),
                payloads = listOf(receipt.encodeToByteArray()),
            ).single()
            val sigBase58 = Base58.encodeToString(signatureBytes)
            haptics.triggerReceiptConfirmed()
            _uiState.update {
                it.copy(
                    signedReceiptText = receipt,
                    signedReceiptSignature = sigBase58,
                )
            }
            "Signed Risk Receipt for ${state.selectedToken.symbol}"
        }
    }

    fun disconnect() = viewModelScope.launch {
        performWalletAction {
            seekerConnect.disconnect()
            _uiState.update {
                it.copy(signedReceiptSignature = null, signedReceiptText = null)
            }
            "Disconnected wallet"
        }
    }

    private suspend fun performWalletAction(action: suspend () -> String?) {
        _uiState.update { it.copy(isWalletLoading = true, walletMessage = null) }
        try {
            val message = action()
            _uiState.update { it.copy(walletMessage = message) }
        } catch (e: SeekerConnectException) {
            _uiState.update {
                it.copy(walletMessage = "Wallet ${e.code}: ${e.message ?: "interaction failed"}")
            }
        } catch (e: IllegalStateException) {
            _uiState.update {
                it.copy(walletMessage = e.message ?: "Wallet action unavailable")
            }
        } finally {
            _uiState.update { it.copy(isWalletLoading = false) }
        }
    }

    companion object {
        fun buildRiskReceipt(
            token: TokenPoolMetrics,
            assessment: RiskAssessment,
            chain: String,
        ): String =
            "SeekerPulse Risk Receipt | Token: ${token.symbol} (${token.mintAddress}) | " +
                "Score: ${assessment.score}/100 (${assessment.tier.label}) | " +
                "Price: ${RiskScorer.formatPriceUsd(token.priceUsd)} | " +
                "Liq: ${RiskScorer.formatCompactUsd(token.liquidityUsd)} | " +
                "Source: ${token.dataSource.badgeLabel} | Chain: $chain"
    }
}
