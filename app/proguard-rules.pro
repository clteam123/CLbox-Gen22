# CLbox uses platform APIs only. Keep default Android optimizer rules.

# Preserve public XTC Share SDK API classes when the official AAR is added.
-keep class com.xtc.shareapi.** { *; }
