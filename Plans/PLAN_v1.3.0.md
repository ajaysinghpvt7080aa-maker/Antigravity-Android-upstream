# Antigravity for Android — v1.3.0 Release Plan

**Target Version:** `1.3.0` (`versionCode = 5`)  
**Theme:** Tested Multi-Backend Modes (Desktop Hub & BYOK), Developer Terminal & Git Tooling, Split Web Preview, and Workspace Portability

---

## Overview

**v1.2.0** shipped Antigravity `2.36.0` support, instant model/Orchestrator initialization, landscape Tablet / portrait Phone auto-switching, adaptive multi-column layouts, Share Sheet & Quick Settings integrations, biometric lock, and Host Logs & Diagnostics while locking Host Settings to **On-Device Standalone** until remote/BYOK backends are fully verified.

**v1.3.0** focuses on end-to-end verification of alternative backend modes, in-app developer & web preview tooling, and richer workspace/Git workflows.

---

## Phase 1: Multi-Backend Verification & Re-Enablement

1. **End-to-End Desktop Hub Pairing & mDNS Verification**
   - Test `DesktopHubDiscovery` (ZeroConf/mDNS) and manual host/port/CSRF pairing against a live desktop Antigravity Hub over Wi-Fi/LAN and Tailscale/WireGuard.
   - Verify streaming RPCs, file sync, and cloud/local project separation when switching between On-Device Standalone and Desktop Hub.
2. **Gemini API (BYOK) End-to-End Verification**
   - Validate `LOCAL_GEMINI_FALLBACK` with Android KeyStore-encrypted Gemini API keys, tool calling, streaming responses, and clear error reporting for invalid/rate-limited keys.
3. **Host Settings Mode Switcher Restoration**
   - Re-enable the **Backend Mode** selector (`On-Device Standalone`, `Desktop Hub`, `Gemini API (BYOK)`) in `SettingsScreen.kt` once both paths pass automated and on-device verification.

---

## Phase 2: In-App Web Preview & Developer Tooling

1. **Split Web Preview Tab & Local Port Forwarding UI**
   - Add a split/floating in-app WebView preview for local dev servers (`localhost:3000`, `5173`, `8080`, etc.) running inside PRoot, plus a port-forwarding manager in Host Settings / Browser tab.
2. **Custom User-Agent & Viewport Presets**
   - Allow toggling the in-app browser preview between Desktop, Tablet, and Phone viewports.
3. **Mobile DevTools Overlay**
   - Optional Eruda / vConsole toggle inside the in-app WebView preview for inspecting DOM elements, network requests, and console logs on-device.
4. **Full-Screen Terminal & Quick Shell Snippets**
   - Enhance `:feature:terminal` with a dedicated virtual key ribbon (`ESC`, `Ctrl`, `Alt`, `Tab`, arrows) and customizable one-tap command snippets (`git status`, `pytest`, `npm test`, `./gradlew`).

---

## Phase 3: Git, Storage & Workspace Portability

1. **Built-in Git Authentication & Key Manager**
   - Hardware-backed KeyStore storage for SSH private keys and GitHub Personal Access Tokens (PATs), injected cleanly into PRoot `git` operations.
2. **Git Branch & Commit Bottom Sheet**
   - Quick mobile UI for viewing changed files, switching branches, staging changes, and committing without typing long shell commands.
3. **Direct Repository Cloning & `.agproj` Export/Import**
   - Shallow-clone GitHub/GitLab repositories into `{Project Name}/main/` and export/import portable workspace archives.
4. **Two-Way Background SAF Sync & Thermal/Battery Throttling**
   - Reliable bidirectional sync with external Android folders and adaptive polling throttling under low battery / thermal pressure.

---

## Phase 4: Upstream Compatibility & Release Checklist

- [ ] Track upstream Antigravity `2.36.x` / next release updates in `BackendProvisioningManager` and `JetskiBundleLoader` (keeping zero proprietary Google binaries/assets in source or APK).
- [ ] Pass unit tests across `:core:network`, `:core:data`, `:feature:settings`, and `:feature:browser` (`testDebugUnitTest`).
- [ ] Verify On-Device Standalone, Desktop Hub pairing, and Gemini API (BYOK) on **Pixel 10a** (`arm64` native) and **Galaxy Tab A8 (SM-X200)** (`ARMv8.0` QEMU mode + landscape/portrait tablet layout).
- [ ] Build signed release APK (`versionCode = 5`, `versionName = "1.3.0"`), record SHA-256 in `Updates/RELEASE_v1.3.0.md`, and publish without binaries in git.
