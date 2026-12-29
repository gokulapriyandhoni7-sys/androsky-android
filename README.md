# Androsky — Hands-Free Android AI Assistant

A lightweight Kotlin Android app inspired by the JARVIS Skydive project guide with:
- **Live animated midnight-navy / electric-blue orb UI** (`LiveBackgroundView`, `OrbView`, `WaveformView`)
- **Bottom Background Searches dock** with frosted-glass live chips & quick command bar
- **Dual AI Brain**:
  - `gemini-3.1-flash-lite` via optional Gemini API key (configured inside Control Centre)
  - **Offline / No-API-Key Mode** (works out of the box with zero API keys!)
- **Hands-Free Actions**:
  - `"Call Amma"` → looks up contact + places call via `ACTION_CALL`
  - `"Send hi message to 8248831280 via WhatsApp"` → opens WhatsApp deep link (`+91`) + taps Send via `AccessibilityService`
  - `"Open YouTube and search ..."` → YouTube intent search
  - System navigation (`go back`, `go home`, `scroll down`, `tap <label>`) via `AccessibilityService`
  - Safety confirmation gate for calls & WhatsApp sends

## Install
1. Download `Androsky-v1.0.0.apk` from the **Releases** page.
2. Enable **Install unknown apps** if prompted and install.
3. Grant Microphone, Contacts, and Phone permissions.
4. Tap the top-right eye icon (or Control Centre menu) to enable **Androsky Hands-Free Control** in Android Accessibility Settings.
