# Google Play gplayapi / ProtobufLite / Kotlinx Serialization (Play HTML & API)
# -----------------------------------------------------------------------------
-keep class com.aurora.gplayapi.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}
-keep,includedescriptorclasses class com.aurora.gplayapi.**$$serializer { *; }
-keepclassmembers class com.aurora.gplayapi.** {
    *** Companion;
}
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep class kotlinx.serialization.KSerializer { *; }
-dontwarn com.aurora.gplayapi.**
-dontwarn org.jsoup.**
-dontwarn kotlinx.serialization.**
