# Release signing

The release APK is signed with your own key, which is never stored in this repository.
CI reads the key from GitHub secrets. Without the secrets, the build still runs and signs with the debug key.

## One-time: create the key

Any computer with Java installed (`keytool` comes with it). Choose your own passwords and alias.

    keytool -genkeypair -v -keystore ts-release.keystore -alias ts-release -keyalg RSA -keysize 2048 -validity 10000

Keep `ts-release.keystore` and its passwords safe. Losing them means future updates cannot be signed with the same key.

## Add the secrets to GitHub

Repository → Settings → Secrets and variables → Actions → New repository secret:

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | the keystore file encoded in base64 (`base64 -w0 ts-release.keystore`) |
| `RELEASE_STORE_PASSWORD` | the keystore password |
| `RELEASE_KEY_ALIAS` | the alias, for example `ts-release` |
| `RELEASE_KEY_PASSWORD` | the key password |

## Result

Each CI run builds the release APKs and uploads them as the `ts-launcher-release-apk` artifact.
