# Worship publishing and Play readiness

Owner requested edits to the live content pipeline. Preserve cleared posts and existing devices. No reseeding or live data edits.

## Work log

- Reviewed main at 74be048 and public API revision 238. Hadith changes are published separately from the bundled reader. No dashboard names or intention editor. Manual release could succeed without any AAB.
- 5929690 requires a verified upload certificate for manual main builds. Tag debug APKs remain separate. Signing credentials and Play Console state unconfirmed.
- Backend migration 006, WorshipLibrary, Dashboard, ContentService and Api. Admin pages, bulk archival with stale-row and count checks, reference fields, opt-in publication, eligible post pools and a separate public snapshot of published data. Tests in backend/tests/run.php. CI 50866810176 passed both new tests, but an old wall-clock-based authentication test crossed the 15-minute boundary. a0d8920 injected time for test purposes and verified both sides of the limit. Backend CI 50867247610 passed all 61 tests, including role and CSRF checks. VPS rollout still requires a confirmed host.
- Android reads the public catalogue independently of the post cursor. A valid empty hadith list overrides the local seed. Editor grades are unverified. App UI now includes full post texts, names, intentions, prayer information and direct links from عبادتي. Configured 07:00 and 21:00 posts share the existing daily cap. Tests cover rotation, parsing, grades, sunrise and overnight calculations. Android CI pending.
