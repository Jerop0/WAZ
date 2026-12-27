# Release 1.0.2: signing secrets, copy and share, and the signed build

Source request: the owner's prompt of 2026-12-27 and its addition of the same day (task 4b).

| No. | Task | Status |
|---|---|---|
| 1 | Privacy page and Google Play texts match 1.0.2 | TEXTS DONE; the page waits for the company name and email |
| 2 | Release check on an emulator | WRITTEN; first run with the signed build |
| 3 | Signing key | TODO (none on the VPS; GitHub is asked first) |
| 4 | Four secrets in GitHub | TODO |
| 4b | «نسخ» and «مشاركة» for every post, text and notification | IN PROGRESS |
| 5 | Signed build | TODO |
| 6 | Check the files | TODO |
| 7 | Backup and report | TODO |

## Decisions

- **Privacy page.** Wrong for 1.0.2 and corrected: the approximate location is read again when the app is opened (at most every
  six hours), not once; the floating card permission and the YouTube links no longer exist; the goals screens are not reachable;
  the city name, unlike the coordinates, is in the daily rows that Android may back up.
- **Log time.** nginx writes this site to the shared `access.log`: daily rotation, 14 kept, so at most 15 days.
- **Release check.** `tools/device/open_release.sh` opens the signed APK, visits the main pages, opens it a second time from
  cold, and fails on a crash, an ANR, a lost process or an error in the app's own log. It was tried here with a stand-in for
  `adb` (one good run and four kinds of failure). The job has no secrets.
- `gh` on the VPS is another program, so the official one is in `/opt/github-cli` (checksum verified).

## Work log

- 2026-12-27: no `*.jks` or `wadhakkir-signing` under /root, /home, /srv/wadhakkir, /WAZ, /etc or /opt, except Android debug keys.
- The in-app settings text says the approximate location «لا يدخل في النسخ الاحتياطي». True for the coordinates; the city name can be.
