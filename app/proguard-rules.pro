# Keep Readium & kotlinx.serialization models
-keepattributes *Annotation*, Signature
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-dontwarn org.readium.**
