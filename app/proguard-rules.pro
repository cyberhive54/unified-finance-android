# kotlinx.serialization keep rules (release R8, audit M9).
# Standard rules from kotlinx.serialization docs, plus broad keeps for this
# app's model/domain classes (small codebase; finance correctness > size).
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, AnnotationDefault

-if @kotlinx.serialization.Serializable class * { <fields>; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class ** { *** serializer(...); }
-keepclassmembers class ** {
    *** Companion;
}
-if @kotlinx.serialization.Serializable class ** { *** Companion; }
-keepclassmembers class **$Companion {
    *** serializer(...);
}
-keep,includedescriptorclasses class com.ezfinance.app.**$$serializer { *; }
-keepclassmembers,includedescriptorclasses class com.ezfinance.app.** {
    *** serializer(...);
}
-dontnote kotlinx.serialization.**

# App models/domain are decoded reflectively via serializers; keep them intact.
-keep class com.ezfinance.app.data.model.** { *; }
-keep class com.ezfinance.app.domain.** { *; }
-keep class com.ezfinance.app.data.munim.** { *; }
