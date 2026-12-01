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
   auto-generated notes and the APK attached. It builds the **debug** APK (no signing
   secrets committed). To ship a signed release APK, add a keystore via encrypted repo
   secrets and switch the workflow to `assembleRelease` with a signing config.

The installed version is shown in **الإعدادات → عن التطبيق**.
