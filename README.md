<div align="center">

<img src="repo-assets/main-logo.png" width="140" alt="Aura Authenticator Logo"/>

# Aura Authenticator

### A 100% offline TOTP authenticator for Android — dressed in Liquid Glass.

**No account. No internet permission. No tracking. Your keys never leave your device.**

<p align="center">
  <a href="https://github.com/mohsinmomin440">
    <img alt="Developer" src="https://img.shields.io/badge/Developer-Mohsinali_Momin-0A84FF?style=for-the-badge&logo=github&logoColor=white" />
  </a>
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10_to_15+-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="100% Offline" src="https://img.shields.io/badge/Privacy-100%25_Offline-00F2FE?style=for-the-badge&logo=shield&logoColor=black" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Code-Kotlin_Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
  <a href="LICENSE.txt">
    <img alt="License" src="https://img.shields.io/badge/License-UOL--1.0-F9A825?style=for-the-badge" />
  </a>
</p>

<br/>

## 📱 App Preview

<table>
  <tr>
    <td align="center" width="50%">
      <img src="repo-assets/homepage-main.png" width="300" alt="Aura Authenticator Home Screen - Live TOTP cards with individual countdown rings and floating dock"/><br/>
      <b>Home Screen (AuraAuth)</b><br/>
      <sub>Live codes with individual countdown rings, instant tap-to-copy & floating glass dock</sub>
    </td>
    <td align="center" width="50%">
      <img src="repo-assets/settings-page_top-main.png" width="300" alt="Aura Authenticator Settings - Security, Biometrics, Auto-Lock, and Theme Switcher"/><br/>
      <b>Settings & Appearance</b><br/>
      <sub>Hardware security toggles, auto-lock grace & 10 customizable accent themes</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="repo-assets/app-enterance_password-screen.png" width="300" alt="Glass PIN Lock Screen"/><br/>
      <b>Security Gate</b><br/>
      <sub>Frosted glass PIN lock with biometric prompt, haptics & RAM-wipe lockout protection</sub>
    </td>
    <td align="center" width="50%">
      <img src="repo-assets/settings-page_bottom.png" width="300" alt="Data Management and Credits - Mohsinali Momin"/><br/>
      <b>Data & Credits</b><br/>
      <sub>Password-encrypted backup/restore & developer profile @mohsinmomin440</sub>
    </td>
  </tr>
</table>

</div>

---

Most authenticator apps either look like a spreadsheet from 2014, or quietly upload your
secrets to somebody's cloud. **Aura Authenticator does neither.** It generates your 2FA codes entirely on
your own device, stores them behind hardware-backed encryption, wraps it all in a
dark, translucent, iOS-inspired liquid glass UI — and its APK is *physically incapable* of
connecting to the internet.

---

## ✨ Features & Customization

- **🔌 Truly offline, by construction** — the app requests only `CAMERA`, `USE_BIOMETRIC`, and
  `VIBRATE`. The `INTERNET` permission is *explicitly stripped* from the final APK
  (`tools:node="remove"`), so even a transitive library can't sneak networking in.
  No account, no cloud sync, no telemetry — ever.
- **🧊 Liquid Glass UI** — translucent frosted glass panels, drifting ambient gradient blobs,
  springy press animations, a floating glass dock with a raised FAB, glass bottom sheets,
  and contextual toasts. Dark OLED design saves battery.
- **🎨 10 Dynamic Accent Themes** — completely customized appearance switcher:
  - 🌌 **Aurora** (Deep Blue & Violet)
  - ⚡ **Cyberpunk** (Electric Cyan & Neon Magenta)
  - 👑 **Midnight Gold** (Champagne Gold & Amber)
  - 🔮 **Ultraviolet** (Vivid Purple & Electric Violet)
  - 🌸 **Blossom** (Neon Pink & Rose)
  - 🌊 **Lagoon** (Aquamarine & Sky Blue)
  - 🌿 **Verdant** (Emerald & Mint)
  - 🔥 **Ember** (Sunset Orange & Gold)
  - 🌹 **Crimson** (Vivid Scarlet & Magenta)
  - 🛡️ **Stealth** (Platinum Silver & Monochromatic Glass)
- **⏱️ Standards-compliant TOTP** — RFC 6238 (HOTP underneath), 6-digit codes with live
  seconds countdown rings per card, header countdown dial, configurable period and digit count,
  tap-to-copy with automatic clipboard wipe.
- **📷 On-device QR enrolment** — scan `otpauth://` QR codes with CameraX + ML Kit.
  The bundled models run 100% locally; no network connection is ever required.
- **🔒 Hardware-backed vault** — every secret is sealed with AES-256-GCM under the Android
  Keystore (StrongBox when your device has it, TEE otherwise).
- **🔢 PIN with Argon2id** — only a memory-hard Argon2id hash of your PIN + a
  device-bound pepper survives on disk. Constant-time comparison, brute-force lockouts,
  and a full RAM wipe after repeated failures.
- **👆 Biometric unlock** — unlock with your fingerprint or face (`BIOMETRIC_STRONG`)
  instead of typing the PIN.
- **⏳ Auto-lock on your terms** — lock instantly, or after 30s / 1m / 5m in the background.
- **📦 Password-encrypted backups** — export everything to a file sealed with
  PBKDF2-HMAC-SHA256 (300,000 iterations) + AES-256-GCM. Import it on any device.
  Your backup password is never stored.
- **📵 Screenshot-proof & clipboard-safe** — `FLAG_SECURE` on every screen (no screenshots,
  no screen recording, no app-switcher previews) and copied codes auto-wipe from the
  clipboard after 30 seconds.

---

## 🔐 Security Architecture

| Layer | Protection |
|---|---|
| **Vault at rest** | Per-entry **AES-256-GCM** envelopes with a fresh 12-byte random IV per write, stored inside `EncryptedSharedPreferences` — double-encrypted storage; tampering with any byte fails closed |
| **Key custody** | **Android Keystore** (StrongBox when available, TEE fallback) — key material never leaves secure hardware |
| **PIN** | Never stored in plaintext — only **Argon2id** (memory-hard) of `PIN ∥ pepper`, with the 32-byte pepper sealed by Keystore; constant-time comparison |
| **Brute force** | 5 wrong PINs → 30s lockout · 10 wrong → 5 min lockout **+ full RAM wipe** of every decrypted secret |
| **Backups** | PBKDF2-HMAC-SHA256 (300,000 iterations, random salt) → AES-256-GCM; wrong password or tampered file = rejected import |
| **Runtime hygiene** | `FLAG_SECURE` everywhere, clipboard auto-wipe (30s), secrets held in `CharArray` and zeroed on lock, `allowBackup=false` + cloud/device-transfer extraction rules blocked on Android 12+ |
| **Biometrics** | Standard `BiometricPrompt` (BIOMETRIC_STRONG) gate over the PIN |

---

## 🛠️ Build from source

**Requirements:** Android Studio (or JDK 17+ and Android SDK 35).

```bash
git clone https://github.com/mohsinmomin440/AuraAuthenciatorenciator.git
cd AuraAuth
```

- **Android Studio:** *File → Open* the project, let Gradle sync, press **Run ▶**.
- **Command line:**
```bash
./gradlew :app:assembleDebug
# APK generated at: app/build/outputs/apk/debug/app-debug.apk
```

---

## 📂 Project Structure

```
app/src/main/java/com/mohsinmomin440/auraauth/
├── MainActivity.kt              # Single activity — FLAG_SECURE, edge-to-edge
├── AuraApp.kt                   # Application — boots encrypted settings store
├── backup/
│   └── BackupManager.kt         # Encrypted backup crypto (PBKDF2 + AES-256-GCM)
├── data/
│   ├── Account.kt               # TOTP account model (wipeable CharArray secret)
│   ├── AccountRepository.kt     # Encrypted vault — per-entry sealed envelopes
│   └── SettingsRepository.kt    # Encrypted settings — theme, PIN, biometrics, auto-lock
├── security/
│   ├── BiometricUnlock.kt       # BiometricPrompt (BIOMETRIC_STRONG) unlock gate
│   ├── EncryptionManager.kt     # Per-entry AES-256-GCM seal/open
│   ├── PinManager.kt            # Argon2id PIN hashing, pepper, lockouts
│   └── SecurityManager.kt       # Keystore keys, secure prefs, clipboard, secure delete
├── totp/
│   └── TotpGenerator.kt         # RFC 6238 TOTP (RFC 4226 HOTP underneath)
├── ui/
│   ├── components/AmbientBackground.kt   # Drifting ambient blob backdrop
│   ├── glass/                   # Glass UI kit — panels, controls, sheets, dialogs
│   ├── root/AuraRoot.kt         # Lock gate, auto-lock lifecycle, navigation
│   ├── screens/                 # MainScreen, AddAccount, EditAccount, Scanner, Settings, PinLock
│   └── theme/                   # 10 Accent Palettes + Glass Dark Theme
└── viewmodel/
    └── AuraViewModel.kt         # Lock / RAM-wipe contract + vault state
```

---

## 🙌 Permission Transparency

| Permission | Why it's needed |
|---|---|
| `CAMERA` | Scan `otpauth://` QR codes — every frame is processed on-device |
| `USE_BIOMETRIC` | Optional fingerprint / face unlock |
| `VIBRATE` | Haptic feedback on PIN entry and code copy |

`INTERNET` and `ACCESS_NETWORK_STATE` are **explicitly stripped** from the final APK manifest — Aura Authenticator cannot communicate over the network. 📵

---

<div align="center">

### Developed by Mohsinali Momin

<p>
  <b>Aura Authenticator</b> — Designed, customized, and maintained by <b>Mohsinali Momin</b> (<a href="https://github.com/mohsinmomin440">@mohsinmomin440</a>).
</p>

Derived from the original open-source base by Aryansh Rai.<br/>
Licensed under the [Aura Authenticator License 1.0 (UOL-1.0)](LICENSE.txt).

</div>

