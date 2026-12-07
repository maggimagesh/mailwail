# MailWail keeps no reflection-based code. Android components are kept by AAPT rules.
# Strip all android.util.Log calls from release builds, so nothing is ever logged.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}
