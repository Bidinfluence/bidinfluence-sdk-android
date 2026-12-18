# Public plugin entry points. The real IAB classes are loaded by reflection and are absent
# until a publisher drops in the certified OM SDK AAR.
-keep class com.bidinfluence.omsdk.OmidSessions { *; }
-keep class com.bidinfluence.omsdk.OmidSessionManager { *; }
-keep class com.bidinfluence.omsdk.NoOpOmidSessionManager { *; }
-keep class com.bidinfluence.omsdk.RealOmidSessionManager { *; }

-keep class com.iab.omid.library.bidinfluence.** { *; }
-dontwarn com.iab.omid.library.bidinfluence.**
-dontwarn androidx.media3.**
