# GH Widgets Security Audit Report (2027-01-01)

**Branch:** `security/audit-hardening` (based on `origin/main` at `cc2dda0`)
**Scope:** Android app, release/signing configuration, GitHub Actions workflows, and static site (`site/`). No raw secrets, keys, or tokens are included in this report.

## Summary

| Severity | Area (MASVS) | Status | Finding |
|---|---|---|---|
| Critical | Release signing (`MASVS-CODE`) | Open (human action required) | Historical keystore `keystore/release.p12` was committed in `f05cd0b` and removed from HEAD in PR #5 (`5d9292b`). It remains in Git history and must be treated as permanently compromised. |
| High | Update download integrity (`MASVS-NETWORK`, `MASVS-CODE`) | Hardened in branch | `AppUpdate.downloadAndInstall(...)` previously followed arbitrary redirects with no host/HTTPS allowlist, no size limit, no HTML/non-ZIP guard, no truncation check, no SHA-256 check, and no archive/signature check. Now enforces official initial asset path, HTTPS + GitHub/CDN redirect allowlist, 100 MB cap, Content-Type + ZIP magic header check, length check, SHA-256 digest verification (when GitHub provides `asset.digest`), `PackageManager.getPackageArchiveInfo` package ID + signing certificate comparison, and cleanup on error/cancellation. |
| Medium | CI supply chain (`MASVS-CODE`) | Partially mitigated | Added `persist-credentials: false` to `actions/checkout@v4` in `.github/workflows/pages.yml`. **Unresolved risk:** workflow actions (`actions/checkout@v4`, `setup-java@v5`, `upload-artifact@v4`, `configure-pages@v5`, `upload-pages-artifact@v3`, `deploy-pages@v4`, `softprops/action-gh-release@v2`) are pinned to mutable version tags rather than verified commit SHAs. |
| Low / Medium | Website CSP & headers (`MASVS-NETWORK`) | Partially mitigated | Added `<meta name="referrer" content="no-referrer">` and `<meta http-equiv="Content-Security-Policy">` to `site/index.html`. **Limitation:** `frame-ancestors` is not supported in `<meta>` CSP tags; clickjacking protection requires HTTP response headers (GitHub Pages does not expose custom header rules). |
| Info | Auth, storage, manifest (`MASVS-STORAGE`, `MASVS-PLATFORM`) | Verified clean | Public unauthenticated GitHub APIs only (no PAT/token storage). `android:allowBackup="false"` and `data_extraction_rules.xml` exclude all cloud-backup/device-transfer domains. Widget receivers are `android:exported="false"`; `HeatmapWallpaperService` requires `BIND_WALLPAPER`. All widget/notification `PendingIntent`s use `FLAG_IMMUTABLE` (only `AddWidget.kt` uses `FLAG_MUTABLE \| FLAG_ONE_SHOT` for launcher pin callback). |

## Human Rotation & Reinstall Checklist

1. Generate a **new** private PKCS12 release keystore offline (do not commit it).
2. Configure GitHub Actions secrets: `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.
3. Publish a new tagged release signed by `build-apk.yml` and verified with `apksigner`.
4. Inform users to uninstall builds signed with the old compromised key and reinstall from the official GitHub Releases page (local settings/widgets reset once).
5. Pin GitHub Actions workflows to verified full commit SHAs and run dependency vulnerability scanning (e.g., Dependabot / OSV-Scanner) in CI.

## Exact Limitations

- Unit tests cover pure verification helpers (`parseRelease`, `isAllowedDownloadUri`, `isOfficialReleaseAssetUri`, `parseSha256Digest`, `verifyDownloadMetadata`, `verifyArchiveMetadata`); they do **not** exercise a real signed APK install or platform signature verification on a physical Android device/emulator.
- Historical signing key rotation and secret updates are human-only actions and were not performed; existing builds signed with the exposed key still trust it until users uninstall and reinstall.
- Workflow actions remain pinned to mutable version tags (`@v2`–`@v5`) because live upstream SHA resolution was not performed in this pass.
- No live browser check of the site CSP and no automated CVE/OSV dependency advisory scan were run in this environment.
