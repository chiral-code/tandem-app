# kotlinx.serialization keeps generated serializers for @Serializable classes.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class app.tandem.** {
    *** Companion;
}
-keepclasseswithmembers class app.tandem.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# SQLCipher is called from native code; keep its classes and members.
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }
