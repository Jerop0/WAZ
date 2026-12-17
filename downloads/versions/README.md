# Cutting a new version

1. Bump **both** values in `app/build.gradle.kts` (the single source of truth):
   - `versionCode` — integer, **monotonically increasing**, never reset.
   - `versionName` — semantic, e.g. `0.3.0`.
2. Update `downloads/CHANGELOG.md` with the changes.
3. Commit to `main` and push.
4. Tag the release and push the tag:
   ```sh
   git tag v0.3.0
   git push origin v0.3.0
   ```
5. The `Android Release` workflow builds the APK and publishes a GitHub Release with
   auto-generated notes and the debug APK attached.
6. Google Play bundle: add four repository secrets once — `WAZ_KEYSTORE_BASE64` (the upload
   keystore, `base64 -w0 upload.jks`), `WAZ_KEYSTORE_PASSWORD`, `WAZ_KEY_ALIAS`, `WAZ_KEY_PASSWORD`.
   A tag, or a manual run of `Android Release`, then also builds a signed `.aab` and keeps it as the
   `wadhakkir-release-aab` workflow artifact. Nothing is uploaded to Google Play automatically.
   The release build leaves out Protected Day (see `app/src/debug/AndroidManifest.xml`).

The installed version is shown in **الإعدادات → عن التطبيق**.
