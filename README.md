# X Keyboard

**Privacy-First, Offline-Capable Android Keyboard (`InputMethodService`) & UX Case Study**

Architected and designed from an **AI Architect & Product Designer** perspective to solve mobile keyboard data-breach anxiety: **zero keystroke tracking, zero analytics SDKs, zero license/credit limits, and volatile local-only learning**, paired with SwiftKey-inspired multilingual adaptability, Pixelboard-inspired quick AI strip workflows, tactile ColorOS/Keys Cafe visual polish, and unified WCAG AA brand ergonomics.

> **Figma Design System & Behance Presentation Slides:** [Open Figma File](https://www.figma.com/design/IwZtG8XpOpo2rpz3gg2lxP)

---

## UI Showcase

| Settings Home (Logo Wordmark & Brand System) | Stepped QWERTY & Wide Shift/Delete (`560ms` Border Pulse) |
| :---: | :---: |
| ![Settings Home](docs/screenshots/settings-home.png) | ![Stepped QWERTY](docs/screenshots/keyboard-stepped-wide-modifiers.png) |

| Live Translation Studio (`EN → HI`) | Instant Neural + Offline Chat Translation |
| :---: | :---: |
| ![Live Translation Studio](docs/screenshots/live-translation-studio.png) | ![Live Translation Output](docs/screenshots/live-translate-hindi-result.png) |

| Expanded `✨` AI Hub (`⚙️ Settings` Shortcut) | Multilingual Layout Switching (Hindi Script & `₹`) |
| :---: | :---: |
| ![AI Hub](docs/screenshots/ai-hub-settings-shortcut.png) | ![Hindi Layout](docs/screenshots/hindi-keyboard-layout.png) |

---

## Key UX & Feature Highlights

- **Standard Stepped vs. Full-Width Filled Layout** — Toggle between a classic stepped QWERTY/AZERTY layout (Row 1 full width, Row 2 `90%` stepped, Row 3 full width with **`1.6×` wide `Shift` & `Backspace`** flush with outer edges) and an edge-to-edge Full-Width Filled layout.
- **Dedicated `?123` Symbol Key or Hold-to-Symbol** — Toggle `?123` directly left of Space in *Layout, Keys & Timing*, or disable it to integrate symbols directly onto letter keys via slide-to-select long-press callouts.
- **16 Languages & Adaptive Symbols** — Instant dropdown switching in Settings across English, Hindi, Bengali, Tamil, Telugu, Marathi, Gujarati, Kannada, Malayalam, Punjabi, Spanish, French, German, Portuguese, Russian, and Arabic—automatically updating keys, spacebar script label, punctuation, and localized currency (`₹`, `€`, `₽`, `﷼`, `$`).
- **Hybrid Live Chat Translation** — Enable in *Live Translation* to add a 1-tap `[ ⇄ Target ]` pill in the suggestion strip:
  - Debounced `300ms` background neural pre-translation while typing (`translateBestAsync` in `OfflineTranslationEngine`), showing `"⇄ …"` busy state when uncached and a proactive `↩ Undo Translate` pill.
  - Zero-network conversational SOV fallback (`phraseTable` + clause templates + core dictionary) so translations stay responsive and human-sounding even offline.
- **Tactile Effects & Haptics** — Isolated `560ms` active key border illumination (`triggerKeyBorderPulse`), behind-key Aurora/RGB ripple diffusion, hardware O-Haptics / synthetic acoustic switch profiles (`48kHz`), and spring bounce physics.
- **`✨` AI Hub & Clipboard Manager** — Quick-access `⚙️ Settings` shortcut right in the expanded strip alongside `⇄ Translate`, `📝 Verbatim`, `🔤 Punct`, `📋 Clips` (local 100-clip retention, auto-skipping password/sensitive clips), and offline-preferred voice dictation cleanup (`SmartVoiceEngine`).

## Privacy & Zero-Tracking Architecture

- **Zero Telemetry & Zero Analytics**: Typed text is never logged to Logcat or synced to cloud profiles, with `android:allowBackup="false"` in `AndroidManifest.xml`.
- **Network Scope**: Core typing, prediction, clipboard, layouts, themes, and haptics run 100% offline. `INTERNET` is used exclusively when the user enables **Live Translation** for online neural phrasing (seamlessly falling back offline when disconnected).
- **Volatile & Incognito Safe**: Learned adaptations stay in volatile RAM (`VolatileLearningEngine`) and auto-purge on `ACTION_SCREEN_OFF`; suggestions and learning suspend automatically in password fields and `IME_FLAG_NO_PERSONALIZED_LEARNING`.

## UX & Brand Design System

- **Unified Brand Color**: Sky-Azure (`#4A90E2` light / `#38BDF8` dark) across the geometric split-diagonal `X` logo mark, `Roboto Flex` wordmark, switches, active indicators, and keyboard `Enter` key, paired with `#A8D4FF → #8AC3FA → #5B9FED` 3D ceramic orbs.
- **WCAG AA Accessibility**: `#2C6EBE` high-contrast brand ink (`>= 4.6:1`) on `#FFFFFF`, `#F2F5F9`, and `#EAF3FF` for section headers, tonal status chips (`Enabled ✓`, `Active ✓`, `EN → HI`), and segmented tabs.

## Project Structure

```text
xkeyboard_project/
├── app/
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/
│       │   ├── fonts/                 # LogoTitleFont.ttf & RobotoBrand.ttf
│       │   └── noto3d/                # 3D PNG emoji & hub icons (SIL OFL 1.1)
│       ├── java/com/xkeyboard/
│       │   ├── XKeyboardIME.kt
│       │   ├── XKeyboardView.kt
│       │   ├── OfflineTranslationEngine.kt
│       │   ├── LanguageLayouts.kt
│       │   ├── LiveTranslationActivity.kt
│       │   ├── SmartVoiceEngine.kt
│       │   ├── PredictionEngine.kt
│       │   ├── ClipboardHistoryManager.kt
│       │   ├── SettingsActivity.kt
│       │   ├── SettingsUiComponents.kt
│       │   ├── NeonGlassTitleView.kt
│       │   ├── StyleStudioActivity.kt
│       │   ├── EffectStudioActivity.kt
│       │   ├── LayoutEditorActivity.kt
│       │   ├── SoundSelectorActivity.kt
│       │   ├── KeyboardTheme.kt
│       │   └── KeyboardSettings.kt
│       └── res/
├── docs/screenshots/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── LICENSE
└── NOTICE.md
```

## Build & Install

- **SDK Targets**: `minSdk 26`, `targetSdk 34`, Kotlin `1.9.22`, Java `17`.
- Install APK and enable IME via ADB:
  ```bash
  adb install -r build_out/XKeyboard.apk
  adb shell ime enable com.xkeyboard/.XKeyboardIME
  adb shell ime set com.xkeyboard/.XKeyboardIME
  ```

## License

Code is released under the [MIT License](LICENSE). Third-party emoji asset notices are documented in [NOTICE.md](NOTICE.md).
