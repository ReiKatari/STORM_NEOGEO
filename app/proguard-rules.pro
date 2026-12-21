-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers enum * { *; }

# Keep JNI bridge and native DTOs intact
-keep class ru.stormgames.neogeo.NativeCore { *; }
-keep class ru.stormgames.neogeo.RomInfo { *; }
-keep class ru.stormgames.neogeo.** { *; }

# Keep app models, preferences, RetroAchievements, and Dual-Mirror Updater DTOs
-keep class com.stormneogeo.emulator.model.** { *; }
-keep class com.stormneogeo.emulator.data.** { *; }
-keep class com.stormneogeo.emulator.update.** { *; }
-keep class com.stormneogeo.emulator.vulkandriver.** { *; }
-keep class com.stormneogeo.emulator.sgw.** { *; }

# Keep Parcelables & standard JSON/Coil integrations
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class org.json.** { *; }
-keep class coil.** { *; }
-keep class * implements coil.fetch.Fetcher { *; }
-keep class * implements coil.fetch.Fetcher$Factory { *; }
