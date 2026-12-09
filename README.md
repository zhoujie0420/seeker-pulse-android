# SeekerPulse

**Solana Long-Tail Token Risk Radar & Seeker Mobile Wallet Companion** — native Android Jetpack Compose + Kotlin app built for **Solana Mobile Seeker** and powered by **CoinGecko API**.

> **Powered by CoinGecko API** — Built for the **CoinGecko × Solana Long Tail: Seeker Mobile Apps** track.

## Download APK

- **Latest Debug APK (`v1.0.0`)**: [SeekerPulse-v1.0.0-debug.apk](https://github.com/zhoujie0420/seeker-pulse-android/releases/download/v1.0.0/SeekerPulse-v1.0.0-debug.apk)
- **CI Artifacts**: Every push to `main` runs `./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, publishes `SeekerPulse-v1.0.0-debug.apk`, and boots an Android emulator to capture screenshots (`shot_1.png`–`shot_4.png`) and an 18-second walkthrough (`demo.mp4`).

---

## How CoinGecko API is used

SeekerPulse fetches live Solana long-tail DEX market telemetry without requiring any bundled API key (`CoinGeckoClient.kt` + `GeckoParser.kt`):

1. **Trending Solana Pools (`/api/v2/networks/solana/trending_pools?include=base_token,dex&page=1`)**:
   - Streams trending Solana pools directly from CoinGecko's GeckoTerminal v2 API (`https://api.geckoterminal.com/api/v2`, or an optional user-supplied `COINGECKO_PROXY_URL` build config property).
   - Parses real-time USD price, pool liquidity (`reserve_in_usd`), FDV (`fdv_usd`), 24h volume (`volume_usd.h24`), 1h/24h price change %, and 24h buy/sell transaction counts.
2. **On-Demand Mint Scan (`/api/v2/networks/solana/tokens/{mint}?include=top_pools`)**:
   - Looks up any Solana mint address (typed manually, tapped from presets, or shared via Android's `ACTION_SEND` share sheet) and selects the deepest liquidity pool.
3. **Deterministic Risk Scorer (`0–100`) (`RiskScorer.kt`)**:
   - Scores every token across 4 quantitative dimensions:
     - **Liquidity Depth (USD)** (up to 35 pts)
     - **24h Volume-to-FDV Churn** (up to 25 pts)
     - **1h & 24h Price Swing Volatility** (up to 25 pts)
     - **Buy/Sell Order-Flow Imbalance** (up to 15 pts)
   - Outputs a clear tier (`SAFE`, `WATCH`, `HIGH RISK`) and plain-English findings.
4. **Transparent Offline Resilience**:
   - Displays a **`LIVE COINGECKO`** pill when data comes from live endpoints and falls back cleanly to **`SNAPSHOT FALLBACK`** sample Solana pools when offline or rate-limited.
   - Attribution (`Powered by CoinGecko API`) is displayed in the app header, home-screen widget, and footer.

---

## How Solana Mobile is used

SeekerPulse starts from the official `solana-mobile/templates` (`mobile/kotlin-compose-minimal`) foundation and integrates **`com.solanamobile:seeker-connect` + `com.solanamobile:seeker-connect-compose`** (`0.2.0`):

- **Seeker Connect & Mobile Wallet Adapter (`MainViewModel.kt`)**:
  - Uses `SeekerConnect`, `MwaSeekerLink`, `SharedPreferencesAuthorizationCache`, `SeekerConnectButton`, and `SeekerConnectDialogs`.
  - Defaults to `solana:devnet` with an in-app **`solana:devnet` / `solana:mainnet`** network switch.
- **Sign Risk Receipt**:
  - When connected to a Seeker / MWA-compatible wallet, tapping **Sign Risk Receipt** calls `seekerConnect.signMessages(...)` over a deterministic risk attestation containing the token symbol, mint address, risk score/tier, USD price, liquidity, data source badge, and active chain, then renders the Base58 signature on screen.
- **Phone-Only Native Hardware Features**:
  - **Haptic Risk Vibration (`HapticAlertManager.kt`)**: Triggers a distinct multi-pulse vibration waveform when scanning or selecting `HIGH RISK` pools, and a tactile confirmation pulse upon signing a Risk Receipt.
  - **Local Push Alerts (`RiskNotificationHelper.kt`)**: Creates a high-priority Android notification channel (`seekerpulse_risk_alerts`), handles Android 13+ `POST_NOTIFICATIONS` permission gracefully, and deep-links tapped alerts back to the scanned token.
  - **System Share Sheet Receiver (`AndroidManifest.xml`)**: Registers `ACTION_SEND` (`text/plain`) so sharing a Solana mint or Dexscreener/GeckoTerminal/Solscan URL from Chrome, X, or Telegram opens SeekerPulse directly into that token's scan.
  - **Home-Screen Watchlist Widget (`SeekerPulseWidget.kt`)**: Native `AppWidgetProvider` displaying your pinned token's symbol, USD price, 24h change, and Risk Tier badge directly on the Android launcher.

---

## Project Structure

```text
app/src/main/java/com/seekerpulse/app/
├── MainActivity.kt                  # Jetpack Compose UI, share intent & notification permission handling
├── MainViewModel.kt                 # SeekerConnect MWA session, chain toggle, risk receipt signing
├── data/
│   ├── CoinGeckoClient.kt           # Live GeckoTerminal/CoinGecko HTTPS client + optional proxy override
│   ├── GeckoParser.kt               # org.json parser for trending pools & token endpoints
│   ├── FallbackPools.kt             # Deterministic offline snapshot Solana pools
│   └── WatchlistStore.kt            # SharedPreferences persistence for pinned widget token
├── domain/
│   ├── RiskScorer.kt                # 0-100 deterministic Solana long-tail risk engine
│   └── MintExtractor.kt             # Base58 mint & URL extractor for ACTION_SEND share sheet
├── hardware/
│   ├── HapticAlertManager.kt        # VibratorManager / VibrationEffect risk waveforms
│   └── RiskNotificationHelper.kt    # NotificationChannel & local risk push alerts
├── widget/
│   └── SeekerPulseWidget.kt         # Native Android AppWidgetProvider
└── ui/theme/                        # Obsidian + Solana Mint/Purple Material 3 theme
```

---

## Local Build & Tests

1. Optional: copy `.env.example` to `.env` (or pass `-PCOINGECKO_PROXY_URL=...` if routing through your own proxy; no API key is ever bundled in the APK).
2. Run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```
3. Build debug APK:
   ```bash
   ./gradlew assembleDebug
   ```

## Emulator Screenshots & Demo

GitHub Actions (`android-apk.yml`) automatically runs `emulator-demo` on `pixel_6` (API 34) after every `main` build and uploads:
- `shot_1.png` — Live CoinGecko trending header & Mint Scanner
- `shot_2.png` — Risk Radar gauge & Seeker Mobile Wallet Adapter card
- `shot_3.png` — Trending Solana Long-Tail Pools feed
- `shot_4.png` — Deep-linked `ACTION_SEND` share-sheet token scan
- `demo.mp4` — 18-second vertical phone walkthrough

Download the latest `emulator-media` artifact from the **Actions** tab after pushing to `main`.
