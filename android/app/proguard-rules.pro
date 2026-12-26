# Compose, kotlinx.serialization and AndroidX ship their own rules, and the manifest keeps the activities and services.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
