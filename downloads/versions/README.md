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
5. The tag, or a manual run of the `Android Release` workflow on `main`, builds the signed Play bundle
   (`.aab`), a signed APK and the R8 mapping file, and keeps them as the `wadhakkir-release` workflow
   artifact. It publishes nothing: no GitHub Release and no Google Play upload.
6. It needs four repository secrets, added once by the owner: `WAZ_KEYSTORE_BASE64`,
   `WAZ_KEYSTORE_PASSWORD`, `WAZ_KEY_ALIAS`, `WAZ_KEY_PASSWORD` (see `play-store/OWNER_GUIDE_AR.md`).
   Without them the run stops and names the missing one.
7. Protected Day is not declared in any build since 1.0.0.

The installed version is shown in **الإعدادات → عن التطبيق**.
