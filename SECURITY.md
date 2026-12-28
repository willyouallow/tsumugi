# Security Policy

## Reporting a Vulnerability

If you discover a security issue in Tsumugi (for example in archive extraction, WebView isolation, KeyStore secret handling, WebDAV sync, or ONNX model download verification), please report it privately via **GitHub Security Advisories** ("Report a vulnerability" in the repository's Security tab) instead of opening a public issue.

Please include:
- A clear description of the vulnerability and impact
- Steps to reproduce or a minimal proof of concept
- Affected app version / commit SHA

## Security Design Principles

- **Offline-first & zero telemetry:** No analytics, no crash-reporting SDKs, no hidden background network requests.
- **Per-slot Android KeyStore isolation:** Optional BYOK AI keys and WebDAV passwords are encrypted with separate AES-256-GCM aliases and fail closed if KeyStore is unavailable.
- **Pinned integrity checks:** On-demand Manga-OCR ONNX models are downloaded from immutable HuggingFace commit SHAs with streaming byte caps and pinned SHA-256 verification.
- **Hardened parsers & WebViews:** All ZIP/EPUB/APKG/Yomitan/CBZ/Mokuro/backup imports enforce Zip-Slip path sanitization and byte/entry caps; the Book Reader WebView runs with `blockNetworkLoads = true` and `allowFileAccess = false`.
