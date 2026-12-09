# Project-specific R8 rules.
-keepattributes Signature,*Annotation*

# JVM-only image codecs referenced by :core.
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn com.twelvemonkeys.**

# Optimization.
-allowaccessmodification
-repackageclasses ''
-optimizationpasses 5
-renamesourcefileattribute SourceFile

# Kotlin null-check intrinsics are removed from release code.
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    static void checkNotNull(java.lang.Object);
    static void checkNotNull(java.lang.Object, java.lang.String);
    static void checkExpressionValueIsNotNull(java.lang.Object, java.lang.String);
    static void checkNotNullExpressionValue(java.lang.Object, java.lang.String);
    static void checkReturnedValueIsNotNull(java.lang.Object, java.lang.String);
    static void checkReturnedValueIsNotNull(java.lang.Object, java.lang.String, java.lang.String);
    static void checkFieldIsNotNull(java.lang.Object, java.lang.String);
    static void checkFieldIsNotNull(java.lang.Object, java.lang.String, java.lang.String);
    static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
    static void checkNotNullParameter(java.lang.Object, java.lang.String);
}

# Debug and verbose log calls are removed from release code.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
