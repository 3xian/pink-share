# kotlinx.serialization：保留 @Serializable 类生成的 serializer，避免 R8 裁剪后反序列化失败
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.pinkshare.**$$serializer { *; }
-keepclassmembers class com.pinkshare.** {
    *** Companion;
}
-keepclasseswithmembers class com.pinkshare.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

# 服务端通过反射无关的显式调用工作，仅需保留入口
-keep class com.pinkshare.MainActivity { *; }
-keep class com.pinkshare.PinkShareApp { *; }
-keep class com.pinkshare.service.ShareService { *; }

# 前台服务通知与系统服务相关回调
-keepclassmembers class * extends android.app.Service {
    public <init>();
}

# 保留行号，便于线上崩溃定位
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
