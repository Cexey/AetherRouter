<div align="center">

<img src="./1795878671612.jpg" alt="AetherRouter Banner" width="100%" />

# ⚡ AetherRouter

**A high-craft, offline-first OpenRouter & universal AI workspace for Android — featuring Autonomous Agent Mode, Skills Studio (`SKILL.md`), Media Creations Studio, MCP Tools, and AES-256-GCM encrypted local storage.**

![Version](https://img.shields.io/badge/version-2.1.0-8A2BE2?style=for-the-badge)
![License](https://img.shields.io/badge/License-MIT-F59E0B?style=for-the-badge)
![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin%202.4-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Database](https://img.shields.io/badge/Room%20DB-Schema%20v8-4285F4?style=for-the-badge&logo=sqlite&logoColor=white)
![UI](https://img.shields.io/badge/Material%203-AMOLED%20%23000000-000000?style=for-the-badge)
![Security](https://img.shields.io/badge/Encryption-AES--256--GCM-crimson?style=for-the-badge)

</div>

---

## ✨ Overview

**AetherRouter** is a native Kotlin & Jetpack Compose Android workspace for [OpenRouter](https://openrouter.ai/) and any **OpenAI-compatible HTTPS provider**. Version **2.1.0** introduces full in-app **Autonomous Agent Mode**—complete with a live visual step planner, pause/resume steering, reusable Agent Profiles, encrypted long-term memory, native GitHub read/commit tools, a **Custom REST Webhook Tool Builder**, and approval-gated write/spend controls—alongside a dedicated **Skills Studio (`SKILL.md`)** supporting YAML frontmatter, plain Markdown, and `.zip` skill packs. Built on **Room Database Schema v8 (18 entities)** and portable passphrase **`.orvault` v4** backups, v2.1.0 builds on the v2.0 Media Creations Studio, Universal Async REST Media Connectors, MCP Hub, and permanent CI signing guard with an automated unit & Robolectric test gate in GitHub Actions.

---

## 🆕 What's New in v2.1.0

Compare: **[v2.0.2 → v2.1.0 Full Changelog](https://github.com/Cexey/AetherRouter/compare/v2.0.2...v2.1.0)**

- **🤖 Autonomous Agent Mode & Visual Step Planner (`AgentToolEngine`, `LiveAgentPlanCard`):** Run multi-step autonomous ReAct loops directly in chat (configurable budget of `3–25` steps, default `12`) with a live collapsible visual plan card, step status badges, real-time Pause/Resume/Stop controls, and optional mid-run user steering guidance before resuming.
- **🛡️ Smart Approval Gates (`AgentActionApprovalDialog`):** Defaults to **Auto-run reads, approve writes & spend** (`AUTO_READ_CONFIRM_WRITE`)—automatically executing read-only lookups while pausing for explicit confirmation with target and payload previews on GitHub commits, memory deletions, write webhooks, destructive MCP tools, and paid media connectors.
- **🧭 Agent Studio & 4 Starter Agent Profiles (`AgentStudioOverlay`, `AgentProfileEditorPanel`):** Launch via the drawer, chat header Agent pill, or `/agent`. Bundle preferred model, system directive, linked `SKILL.md` skills, persona, enabled built-in tool groups, MCP servers, custom webhooks, step budget, approval policy, and memory scope—or start immediately from 4 curated starter templates.
- **🧠 Persistent Encrypted Long-Term Memory Vault (`AgentMemoryEntity`):** Agents can save, recall, and delete structured facts, preferences, project notes, and decisions (`memory_save`, `memory_recall`, `memory_delete`) across **Global** or **Agent-Only** encrypted scopes, with a full Memory Vault browser and editor inside Agent Studio.
- **🐙 Native GitHub Agent Tools & Custom REST Webhook Builder (`CustomWebhookClient`, `WebhookBuilderPanel`):** Equip agents with `github_list_repos`, `github_list_branches`, `github_list_files`, `github_read_file`, and approval-gated `github_commit_file`, plus user-defined REST webhook tools featuring HTTPS enforcement (with explicit LAN/localhost HTTP allowlist), `{{param}}` URL/body templates, encrypted Vault API Key header bindings, secret scrubbing, and live **Test Ping**.
- **📚 Skills Studio & `SKILL.md` Ecosystem (`SkillsStudioOverlay`, `SkillMarkdownCodec`):** Create, edit, preview (live Markdown preview tab), import, and export reusable AI skills in standard `SKILL.md` YAML frontmatter, plain `.md`, or `.zip` skill packs—with global default activation, per-chat toggles, `/skill` slash triggers, and starter templates.
- **🗄️ Room Schema v8 & Portable `.orvault` v4 Backups (`MIGRATION_6_7`, `MIGRATION_7_8`):** Expanded encrypted storage to **18 entities** (`skills`, `agent_profiles`, `agent_memories`, `custom_webhooks`) and upgraded `.orvault` encrypted backups to payload **v4** so every skill, agent profile, memory, and custom webhook survives device switches and reinstalls.
- **🧪 Automated CI Unit Test Gate & Version Sync:** Upgraded `.github/workflows/build-apk.yml` to execute the full **27-test JVM & Robolectric suite** (`:app:testDebugUnitTest`) before assembling signed APKs, bumped metadata to `versionCode 13` / `versionName "2.1.0"`, and synced dynamic MCP client version handshakes automatically.

## 🔐 What's New in v2.0.2

Compare: **[v2.0.1 → v2.0.2 Full Changelog](https://github.com/Cexey/AetherRouter/compare/v2.0.1...v2.0.2)**

- **🔐 Permanent CI Signing Guard & SHA-256 Verification:** Upgraded `.github/workflows/build-apk.yml` to prioritize a permanent `DEBUG_KEYSTORE_BASE64` GitHub Actions secret (with `debug.keystore.base64` fallback), print the certificate `Owner` and `SHA-256` fingerprint on every build, and refuse to sign with a random throwaway key—guaranteeing smooth in-place Obtainium and APK upgrades without losing vault data.
- **🛡️ Hardened Android 12+ Data Extraction & Backup Rules:** Explicitly excluded Keystore-locked Room databases, DataStore preferences, and internal vault files from Android `<cloud-backup>` and `<device-transfer>` rules so non-portable hardware-encrypted files are never copied onto a new phone without passphrase `.orvault` export.
- **🤝 Dynamic MCP Client Version Handshake:** `McpJsonRpcClient` now reports `BuildConfig.VERSION_NAME` dynamically during MCP `initialize` handshakes instead of a static version string.
- **📄 Open-Source MIT License:** Added repository-level [`LICENSE`](./LICENSE) (MIT License, © 2026 Cexey).

## 🛡️ What's New in v2.0.1

Compare: **[v2.0.0 → v2.0.1 Full Changelog](https://github.com/Cexey/AetherRouter/compare/v2.0.0...v2.0.1)**

- **💾 Portable Passphrase `.orvault` Backups & Keystore Recovery (`CryptoManager.decryptStrict`, `ExportManager`):** Added explicit `BackupImportErrorCode` diagnostics (`PASSPHRASE_REQUIRED`, `INVALID_PASSPHRASE`, `DEVICE_KEY_UNAVAILABLE`, `UNSUPPORTED_FORMAT`, `CORRUPT_PAYLOAD`) so cross-device and post-reinstall restores surface clear guidance instead of failing silently.
- **🔒 Biometric-Safe Activity-Scoped SAF Restore (`MainActivity`):** Moved the SAF `OpenDocument` backup picker launcher to `MainActivity` so selected backup URIs are never dropped when Biometric Vault Lock triggers during `onStop()`, paired with an explicit `BackupImportStatusDialog` for progress, passphrase entry, and restore summaries.
- **📂 Multi-Format Legacy Import & Foreign-Key Protection:** Supports importing `.orvault`, legacy v1 JSON (with BOM and unknown-field tolerance), Markdown (`.md`), and plain text (`.txt`) exports, automatically rebuilding the encrypted search index and protecting foreign keys if orphan messages exist.
- **🧪 Automated Backup & Restore Test Coverage (`BackupImportFlowTest`):** Added Robolectric test coverage validating portable passphrase round-trips across separate Keystore keys, Keystore mismatch error surfacing, Markdown/legacy JSON round-trips, and orphan-message safety.

## 🎨 Highlights from v2.0.0

Compare: **[v1.0.0 → v2.0.0 Full Changelog](https://github.com/Cexey/AetherRouter/compare/v1.0.0...v2.0.0)** *(35 files changed)*

- **🎨 Media Creations Studio (`MediaCreationsStudioOverlay`):** Persistent gallery independent of chat history so generated and imported media survive chat deletion. Supports immediate local auto-caching (protecting expiring signed URLs), collection tags, favorites, notes, titles, source metadata, FileProvider sharing, and one-tap AI Edit / Animate handoff.
- **🖼️ Inline Media Manager & Gallery (`InlineMediaManager`, `InlineMediaGallery`):** Renders generated/returned images and videos inline inside chat bubbles with a fullscreen lightbox, zero-permission MediaStore gallery saving, base64 local caching, image dimension probing, and embedded **Media3 ExoPlayer** video playback.
- **✂️ Quick Visual Editor (`QuickVisualEditorOverlay`):** Non-destructive on-device image editing with rotation (0°/90°/180°/270°), horizontal/vertical flip, aspect ratio presets (`free`, `1:1`, `4:5`, `16:9`, `9:16`), and real-time color matrix sliders (brightness, contrast, saturation, warmth).
- **🔌 Universal Custom LLM Providers (`CustomLlmProvider`, `UniversalProvidersAndConnectorsUi`):** Add any OpenAI-compatible HTTPS endpoint alongside OpenRouter, filter models per provider inside Model Picker, sync provider models, manually register model IDs, and run OpenAI-compatible image generation & editing.
- **🎬 Universal Async REST Media Connectors (`RestMediaConnectorClient`):** Provider-agnostic HTTPS image & video connector engine supporting both synchronous responses and configurable submit → poll → extract async jobs (JSON dot-path mapping, custom templates, status values, poll intervals/timeouts), usable in both Media Studio and as live chat tools.
- **🧰 Upgraded MCP Tools Hub (`McpJsonRpcClient`, `UniversalVaultAndMcpComponents`):** Streamable HTTP sessions, live latency connection tester, prompt discovery & slash prompt argument dialogs, per-tool enable/disable switches, trust scopes (`ONCE`, `SESSION`, `ALWAYS`), cost-confirmation gates, collapsible retryable tool cards, and secret-redacted `mcp.json` import/export.
- **🔑 Universal Provider Key Vault (`VaultApiKeyEntity`):** Centralized encrypted API key store reusable across OpenRouter, custom LLM providers, MCP servers, custom webhooks, and REST media connectors.

---

## 📲 Download & Install

No coding or compiling required — install **AetherRouter v2.1.0** directly on Android (7.0+ / API 24+):

### Option 1: Install & Auto-Update with Obtainium (Recommended)
Use **[Obtainium](https://github.com/ImranR98/Obtainium)** to download and keep AetherRouter updated straight from GitHub Releases automatically:
1. Install [Obtainium](https://github.com/ImranR98/Obtainium) on your Android device.
2. Open Obtainium and tap **Add App**.
3. Paste this repository's Releases URL:
   ```text
   https://github.com/Cexey/AetherRouter/releases
   ```
4. Tap **Add**, then **Install** — Obtainium will track and deliver future signed APK updates automatically while keeping your encrypted vault intact.

### Option 2: Direct APK Download
1. Go to the **[GitHub Releases](https://github.com/Cexey/AetherRouter/releases)** page (latest: **[AetherRouter v2.1.0](https://github.com/Cexey/AetherRouter/releases/tag/v2.1.0)**).
2. Download `AetherRouter-v2.1.0-debug.apk` under **Assets**.
3. Open the downloaded `.apk` on your Android device (allow *Install unknown apps* if prompted).

### 🔑 First-Time Setup
1. Launch **AetherRouter** and open **Settings**.
2. Paste your **[OpenRouter API Key](https://openrouter.ai/keys)** (or add any OpenAI-compatible provider under **Custom Providers**).
3. *(Optional)* Add an **OpenRouter Management API Key** for 30-day usage analytics, a **GitHub Personal Access Token (PAT)** for GitHub Studio & Agent GitHub tools, reusable keys in the **Universal Provider Key Vault**, **Skills (`SKILL.md`)**, **Agent Profiles**, **MCP servers**, **Custom REST Webhooks**, or **REST Media Connectors**.

<details>
<summary>🛠️ Build from Source (For Developers)</summary>

#### Prerequisites
- **JDK 21** (CI uses Temurin 21; Android bytecode compiles to Java 11)
- **Gradle 9.3.1** (included via `./gradlew`)
- Android Studio with **API 36** SDK (minor API level 1)

#### Build & Test Steps
1. Clone the repository:
   ```bash
   git clone https://github.com/Cexey/AetherRouter.git
   cd AetherRouter
   ```
2. Copy `.env.example` to `.env` if configuring local secrets via the Secrets Gradle Plugin.
3. Run the JVM & Robolectric unit test suite:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
5. Install the generated APK from `app/build/outputs/apk/debug/` on your Android device (Android 7.0+ / API 24+).

> **CI / Releases:** Pushing to `main` or any `v*` tag triggers [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml), which builds with Java 21 & Gradle 9.3.1, restores the permanent signing keystore from `secrets.DEBUG_KEYSTORE_BASE64` (falling back to `debug.keystore.base64` and refusing throwaway keys), prints the SHA-256 certificate digest, runs the full `:app:testDebugUnitTest` suite, packages `AetherRouter-v<version>-debug.apk`, and automatically attaches it to GitHub Releases on tag pushes.

</details>

---

## 🚀 Key Features

### 🤖 Autonomous Agent Mode, Memory Vault & Custom Webhooks
- **Full In-App Autonomous Loop:** Execute multi-step planning and tool-calling runs (up to 25 steps per turn) with live progress updates, Pause/Resume/Stop controls, and optional mid-run user steering prompts.
- **Reusable Agent Profiles & Starter Templates:** Configure model, system directive, linked `SKILL.md` skills, persona, built-in tool groups, MCP servers, custom webhooks, step budget, memory scope, and approval policy—or launch immediately with 4 built-in starter templates.
- **Approval-Gated Safety Policies:** Auto-run read-only calls while requiring explicit user approval (with target & payload previews) on write, commit, delete, and paid spend actions, or switch per agent to *Confirm All* or *Full Auto*.
- **Encrypted Long-Term Memory Vault:** Persist structured facts, preferences, and project context in AES-256-GCM encrypted Room storage across Global or Per-Agent scopes with in-app browsing, search, and manual editing.
- **Native GitHub & Vault Search Agent Tools:** Inspect GitHub repositories, branches, directory trees, and files, search encrypted chat history, and draft approval-gated file commits directly from chat.
- **Custom REST Webhook Tool Builder:** Create custom HTTP tools with HTTPS enforcement (allowing cleartext HTTP only for explicit LAN/localhost targets), `{{param}}` interpolation, encrypted Vault API Key bindings, response secret scrubbing, and one-tap **Test Ping**.

### 📚 Skills Studio (`SKILL.md`)
- **Multi-Format Skill Support:** Create, edit, import, and share skills using standard `SKILL.md` YAML frontmatter, plain `.md` files, or `.zip` skill packs via `SkillMarkdownCodec`.
- **Flexible Activation:** Enable skills globally by default, toggle per conversation, trigger on demand via `/skill` slash commands, or bundle directly into Agent Profiles.
- **Built-In Editor, Preview & Templates:** Author skills with starter templates, switch seamlessly to a live Markdown preview tab, and back up every skill automatically inside encrypted `.orvault` v4 archives.

### 🧠 Core AI Engine & Multi-Provider Routing
- **OkHttp SSE Streaming:** Real-time token streaming with `reasoning_details` replay and structured API error handling (`OpenRouterApiException`).
- **OpenRouter + Custom OpenAI-Compatible Providers:** Seamlessly switch between OpenRouter and any custom HTTPS OpenAI-compatible LLM/image provider (`CustomLlmProvider`) per conversation, with model syncing and manual model registration.
- **Stateful Model Picker:** Browse, search, filter by provider tab, and sort models with persistent scroll position, query, and sort preferences stored via DataStore.
- **Side-by-Side Model Compare:** Run and compare responses across multiple models in a dedicated comparison overlay.
- **Context, Fallback & Cost Estimator:** Real-time token tracking, fallback model chains, context summarization, cost estimation, and slash-command templates.
- **Live Clock & Smart Replies:** Optional real-time clock/timestamp injection and quick smart-reply generation.

### 🎨 Media Creations Studio, Inline Gallery & Visual Editor
- **Persistent Creations Vault:** `MediaCreation` items live independently of chat threads with immediate local auto-caching, collection tags, favorites, notes, dimensions, and share/AI edit/animate handoff flows.
- **Inline Chat Media:** Images and videos returned by tools or connectors render directly inside message bubbles via `InlineMediaAssetsGallery` with fullscreen lightbox preview and zero-permission MediaStore export.
- **Embedded Video Playback:** Native **Media3 ExoPlayer** surfaces inside both inline chat bubbles and the Media Creations Studio detail view.
- **Quick Visual Editor:** Rotate, flip, crop to aspect ratio presets, and tune brightness, contrast, saturation, and warmth with live GPU color-matrix preview before saving.
- **Rich Markdown & Emoji/GIF Tray:** Full Markdown rendering, syntax-highlighted code blocks, custom sticker packs, and animated GIF support powered by Coil.

### 🛠️ Universal MCP Tools Hub & REST Media Connectors
- **MCP Tools Hub (JSON-RPC):** Session lifecycle management, live latency health checks, dynamic `BuildConfig.VERSION_NAME` client version handshake, prompt discovery with slash argument dialogs, per-tool toggles, `ONCE` / `SESSION` / `ALWAYS` trust scopes, cost confirmation dialogs, collapsible retryable tool cards, and secret-redacted `mcp.json` import/export.
- **Async REST Media Connectors:** Connect any HTTPS image/video generation API with templated JSON request bodies, Vault key linking, dot-path response extraction, recursive media auto-discovery, configurable async polling, and optional chat-tool exposure.
- **Live Web Search & Fetch:** Agentic `openrouter:web_search` and `openrouter:web_fetch` support with a hardened in-app WebView browser (`InAppBrowserOverlay`).
- **Document Extraction:** Attach and extract text from local documents directly into context (`DocumentExtractor`).

### 🔐 Privacy, Key Vault & Encrypted Local Storage
- **AES-256-GCM Encryption at Rest:** All local Room database records (**Schema v8**, **18 entities**) are encrypted via `CryptoManager` with strict Keystore failure detection (`decryptStrict`).
- **Universal Provider Key Vault:** Store and reuse API keys across OpenRouter, custom LLM providers, MCP servers, custom webhooks, and REST media connectors.
- **Biometric Vault Lock:** Hardware-backed biometric lock overlay (`BiometricVaultHelper`) that automatically wipes sensitive in-memory caches and search indices on lock events while preserving Activity-scoped SAF backup imports.
- **Portable Encrypted SAF Backups & Exports (`.orvault` v4):** Passphrase-protected `.orvault` v4 full backups (including chats, personas, skills, agent profiles, encrypted memories, and custom webhooks), multi-format `.json` / `.md` / `.txt` import & export, and Android 12+ Keystore-safe data extraction exclusions.

### 🎭 Persona Studio, Lorebooks & Roleplay Tools
- **SillyTavern V2 Character Cards:** Native parsing and management via `PersonaCardEngine` and `PersonaStudioOverlay`.
- **Global Lorebooks:** Dynamic world-info and lorebook injection across chats (`GlobalLorebook`).
- **Sampler Presets:** Save, switch, and fine-tune custom generation parameters (`SamplerPreset`).
- **Message Swiping:** Generate and swipe between multiple response variants (`MessageSwipe`) directly inside the message bubble.
- **Project Folders:** Organize conversations into structured project workspaces.

### 💻 Credits Dashboard, Code & GitHub Studio
- **Usage & Credits Studio:** Live OpenRouter balance and rate-limit monitoring (`GET /api/v1/key`), plus optional Management API Key integration for 30-day `/api/v1/activity` breakdowns.
- **Built-in GitHub Studio:** Connect a GitHub Personal Access Token (PAT) to browse repos, inspect files, and push code directly from Android—and reuse that connection inside Autonomous Agent Mode.
- **Live Code Artifact Preview:** One-tap code artifact saving and live in-app HTML/JS rendering (`LiveArtifactPreviewOverlay`).

### 🎙️ Expressive Material 3 UX & Voice Mode
- **Appearance Studio:** Material 3 Expressive theming with true `#000000` AMOLED dark mode and bundled fonts (`Plus Jakarta Sans`, `Space Grotesk`, `Newsreader`, `JetBrains Mono`, and `Kalam`).
- **Voice Mode:** Dedicated voice overlay with integrated speech-to-text and text-to-speech (`VoiceEngineManager`).

---

## 🏗️ Project Architecture

```text
app/src/main/java/com/example/
├── MainActivity.kt                           # Single-activity Compose entry + biometric-safe SAF backup launcher
├── core/                                     # Encryption, agents, skills, biometrics, media, personas, voice & exports
│   ├── AgentToolEngine.kt                    # Built-in planner, memory, GitHub, Vault & custom webhook tool schemas
│   ├── BiometricVaultHelper.kt
│   ├── CodeArtifactUtils.kt
│   ├── ContextAndCostEstimator.kt
│   ├── CryptoManager.kt                      # Hardware Keystore AES-256-GCM + decryptStrict recovery checks
│   ├── DocumentExtractor.kt
│   ├── ExportManager.kt                      # Portable passphrase .orvault v4 + legacy JSON/Markdown/TXT restore
│   ├── InlineMediaManager.kt                 # Local media caching, import, editing, sharing & gallery save
│   ├── LiveClockProvider.kt
│   ├── PersonaCardEngine.kt
│   ├── SkillMarkdownCodec.kt                 # SKILL.md YAML frontmatter, plain Markdown & ZIP skill pack codec
│   ├── SmartReplyGenerator.kt
│   └── VoiceEngineManager.kt
├── data/
│   ├── local/                                # Room DB (v8, 18 entities), DAOs, Entities & DataStore preferences
│   │   ├── AetherDatabase.kt
│   │   ├── Daos.kt
│   │   ├── Entities.kt
│   │   └── PreferencesRepository.kt
│   ├── model/                                # Domain, Agent, Skill, Phase 4 & Power Suite models
│   │   ├── AgentModels.kt                    # Agent profiles, starter templates, plans, memories & webhooks
│   │   ├── DomainModels.kt
│   │   ├── Phase4Models.kt
│   │   ├── PowerSuiteModels.kt               # Custom providers, REST media connectors, creations & visual edits
│   │   └── SkillModels.kt                    # Skill documents, starter templates & activation scopes
│   └── repository/
│       ├── UsageRepository.kt
│       └── VaultRepository.kt
├── network/                                  # OpenRouter REST/SSE, LiveWebFetcher, MCP, GitHub, Webhooks & REST Media
│   ├── CustomWebhookClient.kt                # HTTPS/LAN validation, {{param}} interpolation & Vault secret scrubbing
│   ├── GitHubRepository.kt
│   ├── LiveWebFetcher.kt
│   ├── McpJsonRpcClient.kt                   # Sessions, health, prompts, cost gate, live version & mcp.json I/O
│   ├── OpenRouterApi.kt
│   ├── OpenRouterApiException.kt
│   ├── OpenRouterStreamClient.kt
│   └── RestMediaConnectorClient.kt           # Sync/async REST media jobs & custom OpenAI-compatible sync
├── ui/
│   ├── screens/
│   │   └── ChatWorkspaceScreen.kt
│   ├── components/                           # Agent Studio, Skills Studio, Media Studio, MCP, Visual Editor & more
│   │   ├── AgentPlanAndApprovalComponents.kt # Active agent strip, visual plan card & write/spend approval sheet
│   │   ├── AgentProfileEditorPanel.kt        # Agent profile editor (model, skills, tools, memory & policies)
│   │   ├── AgentStudioOverlay.kt             # Agents, encrypted Memory Vault & Custom Webhooks studio
│   │   ├── InlineMediaGallery.kt             # Inline chat image/video cards, ExoPlayer & lightbox
│   │   ├── MediaCreationsStudioOverlay.kt    # Persistent Creations gallery, detail view & generator
│   │   ├── QuickVisualEditorOverlay.kt       # Non-destructive crop/rotate/flip/color matrix editor
│   │   ├── SkillsStudioOverlay.kt            # SKILL.md library, editor, Markdown preview & ZIP import/export
│   │   ├── UniversalProvidersAndConnectorsUi.kt  # Custom providers, REST connectors & MCP JSON UI
│   │   ├── UniversalVaultAndMcpComponents.kt # Vault keys, MCP forms, cost confirmation & status banner
│   │   ├── WebhookBuilderPanel.kt            # Custom REST webhook builder, Vault header binding & Test Ping
│   │   └── ...                               # Appearance, Biometric, Composer, Drawer, GitHub, MCP Hub, Persona, etc.
│   └── theme/                                # Material 3 AMOLED colors & custom typography
└── viewmodel/                                # AppContainer, ChatViewModel & ModelPickerViewModel

app/src/test/java/com/example/                # 27 automated JVM & Robolectric unit tests across 7 suites
├── AgentSystemTest.kt                        # Approval gates, planner, webhook secret scrubbing & Room/v4 backup
├── BackupImportFlowTest.kt                   # Portable .orvault round-trips, Keystore recovery & legacy imports
├── ChatHistoryPersistenceTest.kt             # Encrypted chat & message persistence verification
├── SkillSystemTest.kt                        # SKILL.md YAML frontmatter, ZIP packs & encrypted vault round-trips
└── ...                                       # Phase4StudioUnitTest, ExampleRobolectricTest & ExampleUnitTest
```

---

## 🧰 Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | Kotlin `2.4.21` |
| **UI Toolkit** | Jetpack Compose (`BOM 2024.09.00`) + Material 3 |
| **Networking** | OkHttp `4.10.0` (SSE Streaming & REST) + Retrofit `2.12.0` + Moshi `1.15.2` |
| **Persistence** | Room `2.7.0` (**Schema v8**, **18 entities**) + Jetpack DataStore `1.1.7` |
| **Security** | Android Biometric `1.1.0` + AES-256-GCM (`CryptoManager`) + Keystore-safe extraction rules |
| **Media & Video** | Media3 ExoPlayer `1.5.1` + Coil `2.7.0` (Images & Animated GIFs) |
| **Protocols** | OpenRouter API, OpenAI-Compatible HTTPS APIs, MCP (JSON-RPC), GitHub REST API, Custom REST Webhooks |
| **Testing** | JUnit 4 + Robolectric (**27 tests across 7 suites**, enforced in GitHub Actions CI) |
| **Build & CI** | AGP `9.1.1`, Gradle `9.3.1`, KSP `2.3.5`, JDK 21 (CI) → Java 11 bytecode |
| **SDK Targets** | `minSdk 24` (Android 7.0) → `targetSdk 36` (`compileSdk 36.1`) |
| **App Metadata** | `versionName "2.1.0"` (`versionCode 13`) · `com.aistudio.aetherrouter.vqrmkx` |

---

## 📄 License

Distributed under the **MIT License**. See [`LICENSE`](./LICENSE) for full details.

---

## 👤 Author

Built by **[Cexey](https://github.com/Cexey)** — *Cexey's Creations*
