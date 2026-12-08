# Personal Sideload Keystore

`fultos-sideload.jks` is a dedicated personal sideload signing keystore for **Fultos** (`FultosAgent-v*.apk`).
It is **not** intended for Google Play Store distribution; it exists solely so every sideloaded APK release is signed with the same key and Android allows in-place upgrades without signature mismatch errors.

- Key alias: `upload`
- Default personal sideload store/key password (override via `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_PASSWORD` GitHub secrets when available): `fultos-sideload`
