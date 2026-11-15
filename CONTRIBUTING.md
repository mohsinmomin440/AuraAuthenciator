# Contributing to Aura Authenticator

Thank you for your interest in contributing to **Aura Authenticator**!

## Core Security Principles

Aura Authenticator is engineered with absolute zero-trust privacy:
1. **100% Offline by Construction** — Under no circumstances will network permissions (`INTERNET`, `ACCESS_NETWORK_STATE`) ever be added.
2. **Hardware-Backed Encryption** — All cryptographic vault operations rely on the Android Keystore (StrongBox / TEE) and memory-hard Argon2id.
3. **No Third-Party Analytics or Trackers** — No ads, no logging SDKs, no telemetries.

## Maintainers & Contributors

* **Lead Maintainer & Author:** Mohsinali Momin ([@mohsinmomin440](https://github.com/mohsinmomin440))
* **Co-Developer & Architecture Assistant:** Claude ([@claude](https://github.com/claude))

## Development Workflow

1. Fork the repository.
2. Create your feature branch (`git checkout -b feature/amazing-feature`).
3. Commit your changes (`git commit -m 'feat: Add amazing feature'`).
4. Push to the branch (`git push origin feature/amazing-feature`).
5. Open a Pull Request.
