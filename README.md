<div align="center">

<img src="./1795878671612.jpg" alt="AetherRouter Banner" width="100%" />

# ⚡ AetherRouter

**A high-craft, offline-first OpenRouter & universal AI client for Android — built for power users, creative studios, and mobile-first developers.**

![Version](https://img.shields.io/badge/version-2.0.1-8A2BE2?style=for-the-badge)
![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin%202.4-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Database](https://img.shields.io/badge/Room%20DB-Schema%20v6-4285F4?style=for-the-badge&logo=sqlite&logoColor=white)
![UI](https://img.shields.io/badge/Material%203-AMOLED%20%23000000-000000?style=for-the-badge)
![Security](https://img.shields.io/badge/Encryption-AES--256--GCM-crimson?style=for-the-badge)

</div>

---

## ✨ Overview

**AetherRouter** is a native Kotlin & Jetpack Compose Android workspace for [OpenRouter](https://openrouter.ai/) and any **OpenAI-compatible HTTPS provider**. Version **2.0.0** expands the client into a full mobile AI studio featuring an **Inline Media Manager & Media Creations Studio** (with **ExoPlayer** video playback and a **Quick Visual Editor**), **Universal REST Media Connectors** (sync & async polling for image/video workflows), an upgraded **Universal MCP Hub & Key Vault**, and **Room Database Schema v6** with automatic encrypted persistence.

---

## 🆕 What's New in v2.0.0

Compare: **[v1.0.0 → v2.0.0 Full Changelog](https://github.com/Cexey/AetherRouter/compare/v1.0.0...v2.0.0)** *(35 files changed)*

- **🎨 Media Creations Studio (`MediaCreationsStudioOverlay`):** Persistent gallery independent of chat history so generated and imported media survive chat deletion. Supports local auto-caching (protecting expiring signed URLs), collection tags, favorites, notes, titles, source metadata, sharing, and AI remixing.
- **🖼️ Inline Media Manager & Gallery (`InlineMediaManager`, `InlineMediaGallery`):** Renders generated/returned images and videos inline inside chat bubbles with a fullscreen lightbox, device gallery saving, base64 local caching, image dimension probing, and embedded **Media3 ExoPlayer** video playback.
- **✂️ Quick Visual Editor (`QuickVisualEditorOverlay`):** Non-destructive in-app image editing with rotation (0°/90°/180°/270°), horizontal/vertical flip, aspect ratio presets (`free`, `1:1`, `4:5`, `16:9`, `9:16`), and real-time color matrix sliders (brightness, contrast, saturation, warmth).
- **🔌 Universal Custom LLM Providers (`CustomLlmProvider`, `UniversalProvidersAndConnectorsUi`):** Add any OpenAI-compatible HTTPS endpoint alongside OpenRouter, sync provider models, manually register models, and run OpenAI-compatible image generation & editing.
- **🎬 Universal Async REST Media Connectors (`RestMediaConnectorClient`):** Provider-agnostic HTTPS image & video connector engine supporting both synchronous responses and configurable submit → poll → extract async jobs (JSON dot-path mapping, custom templates, status values, poll intervals/timeouts), plus optional exposure as live chat tools.
- **🧰 Upgraded MCP Tools Hub (`McpJsonRpcClient`, `UniversalVaultAndMcpComponents`):** Full session management, server health checks with latency reporting, prompt discovery & argument dialogs, per-tool enable/disable toggles, trust scopes (`ONCE`, `SESSION`, `ALWAYS`), cost-confirmation gates, active execution banners, and `mcp.json` import/export.
- **🔑 Universal Provider Key Vault (`VaultApiKeyEntity`):** Centralized encrypted API key store reusable across OpenRouter, custom LLM providers, MCP servers, and REST media connectors.
- **🗄️ Room Database Schema v6 (`MIGRATION_4_5` & `MIGRATION_5_6`):** Expanded to **14 entities** including `vault_api_keys`, `custom_llm_providers`, `rest_media_connectors`, and `media_creations` (indexed on `createdAt` and `kind`), plus per-conversation `providerId` and `mcpToolsEnabled`, per-message `mediaAssetsJson` and `toolMetaJson`, and upgraded MCP server metadata.
- **⚙️ Build & CI Pipeline:** Added Gradle Wrapper (`gradlew`, `gradle-wrapper.jar`) and upgraded GitHub Actions (`.github/workflows/build-apk.yml`) to **Java 21** + **Gradle 9.3.1** with automatic release tag version syncing, consistent debug keystore restoration, and APK release attachment.

---

## 📲 Download & Install

No coding or compiling required — install **AetherRouter v2.0.0** directly on Android (7.0+ / API 24+):

### Option 1: Install & Auto-Update with Obtainium (Recommended)
Use **[Obtainium](https://github.com/ImranR98/Obtainium)** to download and keep AetherRouter updated straight from GitHub Releases automatically:
1. Install [Obtainium](https://github.com/ImranR98/Obtainium) on your Android device.
2. Open Obtainium and tap **Add App**.
3. Paste this repository's Releases URL:
   ```text
   https://github.com/Cexey/AetherRouter/releases
   ```
4. Tap **Add**, then **Install** — Obtainium will track and deliver future APK releases automatically.

### Option 2: Direct APK Download
1. Go to the **[GitHub Releases](https://github.com/Cexey/AetherRouter/releases)** page (latest: **[AetherRouter v2.0.0](https://github.com/Cexey/AetherRouter/releases/tag/v2.0.0)**).
2. Download `AetherRouter-v2.0.0.apk` (or `AetherRouter-v2.0.0-debug.apk`) under **Assets**.
3. Open the downloaded `.apk` on your Android device (allow *Install unknown apps* if prompted).

### 🔑 First-Time Setup
1. Launch **AetherRouter** and open **Settings**.
2. Paste your **[OpenRouter API Key](https://openrouter.ai/keys)** (or add any OpenAI-compatible provider under **Custom Providers**).
3. *(Optional)* Add an **OpenRouter Management API Key** for 30-day usage analytics, a **GitHub Personal Access Token (PAT)** for GitHub Studio, reusable keys in the **Universal Provider Key Vault**, **MCP servers**, or **REST Media Connectors**.

<details>
<summary>🛠️ Build from Source (For Developers)</summary>

#### Prerequisites
- **JDK 21** (CI uses Temurin 21; Android bytecode compiles to Java 11)
- **Gradle 9.3.1** (included via `./gradlew`)
- Android Studio with **API 36** SDK (minor API level 1)

#### Build Steps
1. Clone the repository:
   ```bash
   git clone https://github.com/Cexey/AetherRouter.git
   cd AetherRouter
   ```
2. Copy `.env.example` to `.env` if configuring local secrets via the Secrets Gradle Plugin.
3. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
4. Install the generated APK from `app/build/outputs/apk/debug/` on your Android device (Android 7.0+ / API 24+).

> **CI / Releases:** Pushing to `main` or any `v*` tag triggers [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml), which builds with Java 21 & Gradle 9.3.1, restores a consistent debug keystore (preserving app data across updates when `debug.keystore.base64` is present), packages `AetherRouter-v<version>-debug.apk`, and automatically attaches it to GitHub Releases on tag pushes.

</details>

---

## 🚀 Key Features

### 🧠 Core AI Engine & Multi-Provider Routing
- **OkHttp SSE Streaming:** Real-time token streaming with `reasoning_details` replay and structured API error handling (`OpenRouterApiException`).
- **OpenRouter + Custom OpenAI-Compatible Providers:** Seamlessly switch between OpenRouter and any custom HTTPS OpenAI-compatible LLM/image provider (`CustomLlmProvider`) per conversation, with model syncing and manual model registration.
- **Stateful Model Picker:** Browse, search, filter, and sort models across providers with persistent scroll position, query, and sort preferences stored via DataStore.
- **Side-by-Side Model Compare:** Run and compare responses across multiple models in a dedicated comparison overlay.
- **Context, Fallback & Cost Estimator:** Real-time token tracking, fallback model chains, context summarization, cost estimation, and slash-command templates.
- **Live Clock & Smart Replies:** Optional real-time clock/timestamp injection and quick smart-reply generation.

### 🎨 Media Creations Studio, Inline Gallery & Visual Editor
- **Persistent Creations Vault:** `MediaCreation` items live independently of chat threads with local auto-caching, collection tags, favorites, notes, dimensions, and share/remix flows.
- **Inline Chat Media:** Images and videos returned by tools or connectors render directly inside message bubbles via `InlineMediaAssetsGallery` with fullscreen lightbox preview and gallery export.
- **Embedded Video Playback:** Native **Media3 ExoPlayer** surfaces inside both inline chat bubbles and the Media Creations Studio detail view.
- **Quick Visual Editor:** Rotate, flip, crop to aspect ratio presets, and tune brightness, contrast, saturation, and warmth with live color-matrix preview before saving.
- **Rich Markdown & Emoji/GIF Tray:** Full Markdown rendering, syntax-highlighted code blocks, custom sticker packs, and animated GIF support powered by Coil.

### 🛠️ Agentic Tools, Universal MCP & REST Media Connectors
- **MCP Tools Hub (JSON-RPC):** Session lifecycle management, health/latency checks, prompt discovery with argument dialogs, per-tool toggles, `ONCE` / `SESSION` / `ALWAYS` trust scopes, cost confirmation dialogs, active execution banners, and `mcp.json` import/export.
- **Async REST Media Connectors:** Connect any HTTPS image/video generation API with templated JSON request bodies, Vault key linking, dot-path response extraction, recursive media auto-discovery, configurable async polling, and optional chat-tool exposure.
- **Live Web Search & Fetch:** Agentic `openrouter:web_search` and `openrouter:web_fetch` support with a hardened in-app WebView browser (`InAppBrowserOverlay`).
- **Document Extraction:** Attach and extract text from local documents directly into context (`DocumentExtractor`).

### 🔐 Privacy, Key Vault & Encrypted Local Storage
- **AES-256-GCM Encryption at Rest:** All local Room database records (**Schema v6**, 14 entities) are encrypted via `CryptoManager`.
- **Universal Provider Key Vault:** Store and reuse API keys across OpenRouter, custom LLM providers, MCP servers, and REST media connectors.
- **Biometric Vault Lock:** Hardware-backed biometric lock overlay (`BiometricVaultHelper`) that automatically wipes sensitive in-memory caches and search indices on lock events.
- **Encrypted SAF Backups & Exports:** Full backup, restore, and shareable export cards via Android Storage Access Framework (SAF).

### 🎭 Persona Studio, Lorebooks & Roleplay Tools
- **SillyTavern V2 Character Cards:** Native parsing and management via `PersonaCardEngine` and `PersonaStudioOverlay`.
- **Global Lorebooks:** Dynamic world-info and lorebook injection across chats (`GlobalLorebook`).
- **Sampler Presets:** Save, switch, and fine-tune custom generation parameters (`SamplerPreset`).
- **Message Swiping:** Generate and swipe between multiple response variants (`MessageSwipe`) directly inside the message bubble.
- **Project Folders:** Organize conversations into structured project workspaces.

### 💻 Credits Dashboard, Code & GitHub Studio
- **Usage & Credits Studio:** Live OpenRouter balance and rate-limit monitoring (`GET /api/v1/key`), plus optional Management API Key integration for 30-day `/api/v1/activity` breakdowns.
- **Built-in GitHub Studio:** Connect a GitHub Personal Access Token (PAT) to browse repos, inspect files, and push code directly from Android.
- **Live Code Artifact Preview:** One-tap code artifact saving and live in-app HTML/JS rendering (`LiveArtifactPreviewOverlay`).

### 🎙️ Expressive Material 3 UX & Voice Mode
- **Appearance Studio:** Material 3 Expressive theming with true `#000000` AMOLED dark mode and bundled fonts (`Plus Jakarta Sans`, `Space Grotesk`, `Newsreader`, `JetBrains Mono`, and `Kalam`).
- **Voice Mode:** Dedicated voice overlay with integrated speech-to-text and text-to-speech (`VoiceEngineManager`).

---

## 🏗️ Project Architecture

```text
app/src/main/java/com/example/
├── MainActivity.kt                           # Single-activity Jetpack Compose entry point
├── core/                                     # Encryption, biometrics, media, personas, voice, exports & artifacts
│   ├── BiometricVaultHelper.kt
│   ├── CodeArtifactUtils.kt
│   ├── ContextAndCostEstimator.kt
│   ├── CryptoManager.kt
│   ├── DocumentExtractor.kt
│   ├── ExportManager.kt
│   ├── InlineMediaManager.kt                 # [v2.0.0] Local media caching, import, editing, sharing & gallery save
│   ├── LiveClockProvider.kt
│   ├── PersonaCardEngine.kt
│   ├── SmartReplyGenerator.kt
│   └── VoiceEngineManager.kt
├── data/
│   ├── local/                                # Room DB (v6, 14 entities), DAOs, Entities & DataStore preferences
│   │   ├── AetherDatabase.kt
│   │   ├── Daos.kt
│   │   ├── Entities.kt
│   │   └── PreferencesRepository.kt
│   ├── model/                                # Domain, Phase 4 studio & v2.0.0 Power Suite models
│   │   ├── DomainModels.kt
│   │   ├── Phase4Models.kt
│   │   └── PowerSuiteModels.kt               # [v2.0.0] Custom providers, REST media connectors, creations & edits
│   └── repository/
│       ├── UsageRepository.kt
│       └── VaultRepository.kt
├── network/                                  # OpenRouter REST/SSE, LiveWebFetcher, MCP, GitHub & REST Media
│   ├── GitHubRepository.kt
│   ├── LiveWebFetcher.kt
│   ├── McpJsonRpcClient.kt                   # [v2.0.0] Sessions, health, prompts, cost gate & mcp.json I/O
│   ├── OpenRouterApi.kt
│   ├── OpenRouterApiException.kt
│   ├── OpenRouterStreamClient.kt
│   └── RestMediaConnectorClient.kt           # [v2.0.0] Sync/async REST media jobs & custom OpenAI-compatible sync
├── ui/
│   ├── screens/
│   │   └── ChatWorkspaceScreen.kt
│   ├── components/                           # Studios, overlays, galleries, pickers, markdown & browser
│   │   ├── InlineMediaGallery.kt             # [v2.0.0] Inline chat image/video cards, ExoPlayer & lightbox
│   │   ├── MediaCreationsStudioOverlay.kt    # [v2.0.0] Persistent Creations gallery, detail view & generator
│   │   ├── QuickVisualEditorOverlay.kt       # [v2.0.0] Non-destructive crop/rotate/flip/color matrix editor
│   │   ├── UniversalProvidersAndConnectorsUi.kt  # [v2.0.0] Custom providers, REST connectors & MCP JSON UI
│   │   ├── UniversalVaultAndMcpComponents.kt # [v2.0.0] Vault keys, MCP forms, cost confirmation & status banner
│   │   └── ...                               # Appearance, Biometric, Composer, Drawer, GitHub, MCP Hub, Persona, etc.
│   └── theme/                                # Material 3 AMOLED colors & custom typography
└── viewmodel/                                # AppContainer, ChatViewModel & ModelPickerViewModel
```

---

## 🧰 Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | Kotlin `2.4.21` |
| **UI Toolkit** | Jetpack Compose (`BOM 2024.09.00`) + Material 3 |
| **Networking** | OkHttp `4.10.0` (SSE Streaming & REST) + Retrofit `2.12.0` + Moshi `1.15.2` |
| **Persistence** | Room `2.7.0` (**Schema v6**, 14 entities) + Jetpack DataStore `1.1.7` |
| **Security** | Android Biometric `1.1.0` + AES-256-GCM (`CryptoManager`) |
| **Media & Video** | Media3 ExoPlayer `1.5.1` + Coil `2.7.0` (Images & Animated GIFs) |
| **Protocols** | OpenRouter API, OpenAI-Compatible HTTPS APIs, MCP (JSON-RPC), GitHub REST API |
| **Build & CI** | AGP `9.1.1`, Gradle `9.3.1`, KSP `2.3.5`, JDK 21 (CI) → Java 11 bytecode |
| **SDK Targets** | `minSdk 24` (Android 7.0) → `targetSdk 36` (`compileSdk 36.1`) |
| **App Metadata** | `versionName "2.0.0"` (`versionCode 10`) · `com.aistudio.aetherrouter.vqrmkx` |

---

## 👤 Author

Built by **[Cexey](https://github.com/Cexey)** — *Cexey's Creations*
