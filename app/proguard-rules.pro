# WebView JS Bridge
-keep class org.tsumugi.feature.reader.TsumugiJsBridge { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Android manifest entrypoints (Service & ProcessText Activity)
-keep class org.tsumugi.core.audio.TsumugiCommuteAudioService { *; }
-keep class org.tsumugi.app.ProcessTextLookupActivity { *; }

# Kuromoji IPADIC loads dictionary .bin resources relative to Tokenizer's package name
-keep class com.atilika.kuromoji.** { *; }
-dontwarn com.atilika.kuromoji.**

# ONNX Runtime JNI performs hardcoded FindClass("ai/onnxruntime/...") lookups
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Kotlinx Serialization models & JSON backup snapshots (all top-level @Serializable classes)
-keepattributes *Annotation*, InnerClasses
-keep class org.tsumugi.core.model.** { *; }
-keep class org.tsumugi.core.knowledge.KnowledgeBackupSnapshot** { *; }
-keep class org.tsumugi.core.knowledge.ReviewLogBackup** { *; }
-keep class org.tsumugi.core.knowledge.UndoneReview** { *; }
-keep class org.tsumugi.core.knowledge.ReadingSessionBackup** { *; }
-keep class org.tsumugi.core.ai.** { *; }
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
    @kotlinx.serialization.SerialName <fields>;
}
