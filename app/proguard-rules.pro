# Room annotations and generated implementations
-keep class androidx.room.** { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Moshi generated adapters / model annotations
-keep @com.squareup.moshi.JsonClass class * { *; }
-keepclassmembers class **JsonAdapter { *; }

# Preserve generic signatures and annotations used by serializers
-keepattributes Signature,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# Kotlin metadata is required by reflection-based libraries
-keep class kotlin.Metadata { *; }
