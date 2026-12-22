# The app itself needs no reflection. Room, WorkManager, Media3 and Compose ship their own rules.
# Enum constants are saved by name (settings, alarms), so the names must stay the same in every release.
-keepclassmembers enum com.wadhakkir.** { *; }
# Readable stack traces in Play Console together with the uploaded mapping file.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
