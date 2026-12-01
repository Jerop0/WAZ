# V1-13 — More (المزيد) simplification

- **Epic:** V1 · **Priority:** P1 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** V1-01 · **Est:** S

## Why
More must contain exactly: الإعدادات · الصلاة · القرآن · الأحاديث · التركيز. Remove obsolete
entries. Keep Focus and the worship screens functional.

## Scope (code-level)
- `feature/more/MoreScreen.kt`: items = Settings, Prayer (`PRAYER_TRACKER`), Quran
  (`DAILY_QURAN`→reader when V1-10 lands), Hadith (V1-09 route), Focus (`focus` route).
  Add an `onOpenFocus`/`onOpenHadith` callback; wire in `AppRoot.kt`.
- Remove obsolete MoreItems: زاد (WAZ-024), مكتبتي (WAZ-025), المنبه (WAZ-020),
  مصادر التعلم/وردي if not part of approved IA (keep وردي reachable if Today's adhkar links to
  it; otherwise drop from More). Remove التذكيرات entry if its settings fold into
  notifications — confirm with owner; otherwise keep under Settings.
- No My Purpose / My Time / old Wird / old Library entries.

## DB
None.

## Acceptance
- [ ] More shows exactly the five approved destinations; all open working screens; no
      obsolete/placeholder links; Focus preserved.

## Work Log
- (empty)
