package com.seekerpulse.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seekerpulse.app.data.FallbackPools
import com.seekerpulse.app.domain.DataSource
import com.seekerpulse.app.domain.RiskAssessment
import com.seekerpulse.app.domain.RiskScorer
import com.seekerpulse.app.domain.RiskTier
import com.seekerpulse.app.domain.TokenPoolMetrics
import com.seekerpulse.app.hardware.RiskNotificationHelper
import com.seekerpulse.app.ui.theme.CardBorder
import com.seekerpulse.app.ui.theme.CardSurface
import com.seekerpulse.app.ui.theme.ElevatedSurface
import com.seekerpulse.app.ui.theme.GeckoLime
import com.seekerpulse.app.ui.theme.ObsidianBg
import com.seekerpulse.app.ui.theme.RiskCrimson
import com.seekerpulse.app.ui.theme.SeekerPulseTheme
import com.seekerpulse.app.ui.theme.SolanaMint
import com.seekerpulse.app.ui.theme.SolanaPurple
import com.seekerpulse.app.ui.theme.TextMuted
import com.seekerpulse.app.ui.theme.TextPrimary
import com.seekerpulse.app.ui.theme.TextSecondary
import com.seekerpulse.app.ui.theme.WatchAmber
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by lazy {
        ViewModelProvider(this)[MainViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            SeekerPulseTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    viewModel.notifyPermissionResult(granted)
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = ObsidianBg,
                ) { innerPadding ->
                    SeekerPulseScreen(
                        state = state,
                        onQueryChanged = viewModel::updateQueryInput,
                        onScanSubmit = { viewModel.scanInputOrSharedText(state.queryInput) },
                        onQuickScanMint = { mint -> viewModel.scanInputOrSharedText(mint) },
                        onRefreshTrending = viewModel::refreshTrendingPools,
                        onSelectPool = viewModel::selectPool,
                        onPinToWidget = viewModel::pinSelectedToWidget,
                        onSendAlert = {
                            val sent = viewModel.triggerLocalRiskAlert()
                            if (!sent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onSwitchChain = viewModel::switchChain,
                        onConnectWallet = { viewModel.connect(this) },
                        onSignReceipt = { viewModel.signRiskReceipt(this) },
                        onDisconnectWallet = viewModel::disconnect,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
                SeekerConnectDialogs(viewModel.dialogs)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val extraMint = intent.getStringExtra(RiskNotificationHelper.EXTRA_TOKEN_MINT)
        if (!extraMint.isNullOrBlank()) {
            viewModel.scanInputOrSharedText(extraMint)
            return
        }
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                viewModel.scanInputOrSharedText(sharedText)
            }
        }
    }
}

@Composable
fun SeekerPulseScreen(
    state: SeekerPulseUiState,
    onQueryChanged: (String) -> Unit,
    onScanSubmit: () -> Unit,
    onQuickScanMint: (String) -> Unit,
    onRefreshTrending: () -> Unit,
    onSelectPool: (PoolListEntry) -> Unit,
    onPinToWidget: () -> Unit,
    onSendAlert: () -> Unit,
    onSwitchChain: (String) -> Unit,
    onConnectWallet: () -> Unit,
    onSignReceipt: () -> Unit,
    onDisconnectWallet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            HeaderSection(
                state = state,
                onSwitchChain = onSwitchChain,
                onRefreshTrending = onRefreshTrending,
            )
        }

        item {
            ScannerCard(
                query = state.queryInput,
                isLoading = state.isMarketLoading,
                statusText = state.marketStatus,
                onQueryChanged = onQueryChanged,
                onScanSubmit = onScanSubmit,
                onQuickScanMint = onQuickScanMint,
            )
        }

        item {
            RiskRadarCard(
                token = state.selectedToken,
                assessment = state.selectedAssessment,
                hardwareStatus = state.hardwareStatus,
                onPinToWidget = onPinToWidget,
                onSendAlert = onSendAlert,
            )
        }

        item {
            WalletReceiptCard(
                state = state,
                onConnectWallet = onConnectWallet,
                onSignReceipt = onSignReceipt,
                onDisconnectWallet = onDisconnectWallet,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Trending Solana Long-Tail Pools",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Text(
                    text = "${state.trendingPools.size} pools",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
            }
        }

        items(
            items = state.trendingPools,
            key = { "${it.metrics.poolAddress}_${it.metrics.mintAddress}" },
        ) { entry ->
            TrendingPoolRow(
                entry = entry,
                isSelected = entry.metrics.mintAddress == state.selectedToken.mintAddress,
                onClick = { onSelectPool(entry) },
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Powered by CoinGecko API • Solana Mobile Seeker",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Share any Solana mint or Dexscreener/GeckoTerminal URL to SeekerPulse.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
private fun HeaderSection(
    state: SeekerPulseUiState,
    onSwitchChain: (String) -> Unit,
    onRefreshTrending: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "SeekerPulse",
                    style = MaterialTheme.typography.titleLarge,
                    color = SolanaMint,
                )
                Text(
                    text = "Powered by CoinGecko API",
                    style = MaterialTheme.typography.bodySmall,
                    color = GeckoLime,
                )
            }

            val isLive = state.dataSource == DataSource.LIVE_COINGECKO
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isLive) GeckoLime.copy(alpha = 0.16f) else WatchAmber.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, if (isLive) GeckoLime else WatchAmber),
            ) {
                Text(
                    text = state.dataSource.badgeLabel,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isLive) GeckoLime else WatchAmber,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChainChip(
                    label = "solana:devnet",
                    selected = state.chain == SeekerPulseUiState.CHAIN_DEVNET,
                    onClick = { onSwitchChain(SeekerPulseUiState.CHAIN_DEVNET) },
                )
                ChainChip(
                    label = "solana:mainnet",
                    selected = state.chain == SeekerPulseUiState.CHAIN_MAINNET,
                    onClick = { onSwitchChain(SeekerPulseUiState.CHAIN_MAINNET) },
                )
            }
            TextButton(onClick = onRefreshTrending, enabled = !state.isMarketLoading) {
                Text(
                    text = if (state.isMarketLoading) "Syncing…" else "Refresh",
                    color = SolanaMint,
                )
            }
        }
    }
}

@Composable
private fun ChainChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = SolanaPurple.copy(alpha = 0.25f),
            selectedLabelColor = TextPrimary,
            containerColor = CardSurface,
            labelColor = TextSecondary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = CardBorder,
            selectedBorderColor = SolanaPurple,
        ),
    )
}

@Composable
private fun ScannerCard(
    query: String,
    isLoading: Boolean,
    statusText: String,
    onQueryChanged: (String) -> Unit,
    onScanSubmit: () -> Unit,
    onQuickScanMint: (String) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Scan Solana Mint or Shared URL",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Paste mint or Dexscreener/CoinGecko URL",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SolanaMint,
                        unfocusedBorderColor = CardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                )
                Button(
                    onClick = onScanSubmit,
                    enabled = !isLoading && query.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SolanaMint,
                        contentColor = ObsidianBg,
                    ),
                ) {
                    Text("Scan", fontWeight = FontWeight.Bold)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickMintChip("BONK") { onQuickScanMint(FallbackPools.BONK_MINT) }
                QuickMintChip("JUP") { onQuickScanMint(FallbackPools.JUP_MINT) }
                QuickMintChip("WIF") { onQuickScanMint(FallbackPools.WIF_MINT) }
            }

            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun QuickMintChip(symbol: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = ElevatedSurface,
        border = BorderStroke(1.dp, CardBorder),
    ) {
        Text(
            text = "$$symbol",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            color = SolanaMint,
        )
    }
}

@Composable
private fun RiskRadarCard(
    token: TokenPoolMetrics,
    assessment: RiskAssessment,
    hardwareStatus: String?,
    onPinToWidget: () -> Unit,
    onSendAlert: () -> Unit,
) {
    val tierColor = riskTierColor(assessment.tier)
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${token.symbol} • ${token.name}",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${token.pairName} on ${token.dexId.uppercase()} • ${token.mintAddress.take(6)}…${token.mintAddress.takeLast(6)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tierColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, tierColor),
                ) {
                    Text(
                        text = "${assessment.tier.label} • ${assessment.score}/100",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = tierColor,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = RiskScorer.formatPriceUsd(token.priceUsd),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
                val changeColor = if (token.priceChange24hPct >= 0.0) SolanaMint else RiskCrimson
                Text(
                    text = "${RiskScorer.formatPct(token.priceChange24hPct)} (24h) • ${RiskScorer.formatPct(token.priceChange1hPct)} (1h)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = changeColor,
                )
            }

            LinearProgressIndicator(
                progress = { (assessment.score / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = tierColor,
                trackColor = ElevatedSurface,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetricStat("Liquidity", RiskScorer.formatCompactUsd(token.liquidityUsd))
                MetricStat("24h Vol", RiskScorer.formatCompactUsd(token.volume24hUsd))
                MetricStat("FDV", RiskScorer.formatCompactUsd(token.fdvUsd))
                MetricStat("24h B/S", "${token.buys24h}/${token.sells24h}")
            }

            HorizontalDivider(color = CardBorder)

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Risk Findings",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                assessment.findings.forEach { finding ->
                    Text(
                        text = "• $finding",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onPinToWidget,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, SolanaMint),
                ) {
                    Text("Pin to Widget", color = SolanaMint)
                }
                Button(
                    onClick = onSendAlert,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (assessment.tier == RiskTier.HIGH_RISK) RiskCrimson else SolanaPurple,
                        contentColor = TextPrimary,
                    ),
                ) {
                    Text("Send Risk Alert")
                }
            }

            hardwareStatus?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = SolanaMint,
                )
            }
        }
    }
}

@Composable
private fun MetricStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
    }
}

@Composable
private fun WalletReceiptCard(
    state: SeekerPulseUiState,
    onConnectWallet: () -> Unit,
    onSignReceipt: () -> Unit,
    onDisconnectWallet: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, SolanaPurple.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Seeker Mobile Wallet Adapter",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Text(
                text = "Connect your Solana Seeker wallet on ${state.chain} to cryptographically sign a Risk Receipt for ${state.selectedToken.symbol}.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )

            if (state.walletAddress == null) {
                SeekerConnectButton(
                    onClick = onConnectWallet,
                    enabled = !state.isWalletLoading,
                    darkTheme = true,
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, CardBorder),
                ) {
                    Text(
                        text = "Connected: ${state.walletAddress.take(6)}…${state.walletAddress.takeLast(6)}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = SolanaMint,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onSignReceipt,
                        enabled = !state.isWalletLoading,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SolanaMint,
                            contentColor = ObsidianBg,
                        ),
                    ) {
                        Text("Sign Risk Receipt", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onDisconnectWallet,
                        enabled = !state.isWalletLoading,
                    ) {
                        Text("Disconnect", color = TextSecondary)
                    }
                }
            }

            state.signedReceiptSignature?.let { signature ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElevatedSurface)
                        .padding(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Signed Risk Receipt (Base58)",
                            style = MaterialTheme.typography.labelMedium,
                            color = SolanaMint,
                        )
                        Text(
                            text = signature,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = TextPrimary,
                        )
                        state.signedReceiptText?.let { payload ->
                            Text(
                                text = payload,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }

            state.walletMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun TrendingPoolRow(
    entry: PoolListEntry,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val tierColor = riskTierColor(entry.assessment.tier)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) ElevatedSurface else CardSurface,
        ),
        border = BorderStroke(1.dp, if (isSelected) SolanaMint else CardBorder),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${entry.metrics.symbol} • ${entry.metrics.pairName}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${entry.metrics.dexId.uppercase()} • Liq ${RiskScorer.formatCompactUsd(entry.metrics.liquidityUsd)} • Vol ${RiskScorer.formatCompactUsd(entry.metrics.volume24hUsd)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = RiskScorer.formatPriceUsd(entry.metrics.priceUsd),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Text(
                    text = "${RiskScorer.formatPct(entry.metrics.priceChange24hPct)} • ${entry.assessment.tier.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = tierColor,
                )
            }
        }
    }
}

private fun riskTierColor(tier: RiskTier): Color = when (tier) {
    RiskTier.SAFE -> SolanaMint
    RiskTier.WATCH -> WatchAmber
    RiskTier.HIGH_RISK -> RiskCrimson
}
