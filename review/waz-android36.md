# Android 16 and reminder regression review

Android CI reported two DailyCapTest failures from the retired minute cadence. Preserve the 300-tick test, check daily count rollover, and exercise all four supported intervals. Guard impossible delivery windows. Consolidate duplicate switches and preserve edited fixed times after migration.

Use API 36 and AGP 8.10.1 with existing Gradle 8.11.1. Keep the accessibility service protected by its binding permission without requesting that system-only grant. Exclude the location preferences from Android backup and transfer. Keep device fixes out of daily rows. Review Play declarations, Android 16 behavior and release signing independently before publication.

https://support.google.com/googleplay/android-developer/answer/11926878
https://developer.android.com/build/releases/past-releases/agp-8-10-0-release-notes
