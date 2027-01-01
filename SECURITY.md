# Security policy

## Release signing

Older releases used a signing key exposed in the repository's Git history. The release workflow now requires a private PKCS12 keystore supplied through GitHub Actions secrets. Before publishing the first release from this workflow, configure a fresh key with `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD`. Local signed builds use `RELEASE_KEYSTORE_PATH` in place of the Base64 secret and accept environment variables or local Gradle properties.

Android installations signed with the exposed key still trust it. To move to a release signed with the new key, uninstall the old app and install the new APK from this repository's official GitHub Releases page. Uninstalling removes local settings and widgets. Future releases signed with the new key can update that installation.

## Reporting

Use GitHub's private vulnerability reporting when available.
