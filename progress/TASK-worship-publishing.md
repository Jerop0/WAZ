# Worship publishing and Play readiness

Owner requested edits to the live content pipeline. Preserve cleared posts and existing devices. No reseeding or live data edits.

## Work log

- Reviewed main at 74be048 and public API revision 238. Hadith changes are published separately from the bundled reader. No dashboard names or intention editor. Manual release could succeed without any AAB.
- 5929690 requires a verified upload certificate for manual main builds. Tag debug APKs remain separate. Signing credentials and Play Console state unconfirmed.
- Backend migration 006, WorshipLibrary, Dashboard, ContentService and Api. Admin pages, bulk archival with stale-row and count checks, reference fields, opt-in publication, eligible post pools and a separate public snapshot of published data. Tests in backend/tests/run.php. Pending CI and authorized VPS rollout.
