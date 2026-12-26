# Add project specific ProGuard rules here.
# Keep Room entities and MPAndroidChart classes when minifying release builds.
-keep class com.shopims.app.data.local.entity.** { *; }
-keep class com.github.mikephil.charting.** { *; }
