# 侠影 release 混淆规则（v0.27.3 起启用 R8）
# 原则：宁可多 keep，不压崩；第三方库自带 rules 的不再重复写。

# ---------- Chaquopy Python（反射调用多，全 keep） ----------
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**

# ---------- 数据模型：JSON 落盘/缓存/反射，全 keep ----------
-keep class com.movieshell.data.** { *; }
-keepclassmembers class com.movieshell.data.** { *; }

# ---------- domain 模型（v1.1.4 分层第 0 批：model 包移入 domain/model，仍需同款 keep） ----------
-keep class com.movieshell.domain.** { *; }
-keepclassmembers class com.movieshell.domain.** { *; }

# ---------- JS 引擎桥类（v1.1.8：ClassShutter 按源码包名放行，R8 改名后
#   运行时名对不上，Rhino 绑桥即报 "Access to Java class ... is prohibited"，
#   v1.1.6 搬进 core.js 时漏了这条，JS 规则搜书全挂；桥类名必须留住） ----------
-keep class com.movieshell.core.js.** { *; }
-keepclassmembers class com.movieshell.core.js.** { *; }

# ---------- kotlinx.serialization ----------
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keep class kotlinx.serialization.** { *; }
-keepclasseswithmembernames class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---------- Java spider 宿主基类（jar 里子类按原名链接，R8 不许改名） ----------
# v0.42.0：漏了这条导致 release 包里宿主 Spider 被改名，
# jar 中 csp_ 子类链接到 jar 自带副本，as? Spider 全失败（"不是 Spider 子类"）。
-keep class com.github.catvod.crawler.** { *; }

# ---------- Gson（Java spider jar 依赖） ----------
-keep class com.google.gson.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod

# ---------- OkHttp / Okio / Jsoup（Java spider jar 依赖，v1.5.0） ----------
# 2026-11-29 日志＋1.4.35 包 dexdump 实证：release 开 R8 后 okhttp3/okio/jsoup
# 在 dex 里全被改名，jar 里按原名链接的 csp_ 子类报 Failed resolution of:
# Lokhttp3/OkHttpClient（csp_PanWebShare、csp_Bili、csp_YGP 首页/分类 0 条）。
# DexClassLoader 父类本就是壳子自己的 classloader，共享没问题，只差名字被改。
# 同款先例：Spider 基类（v0.42.0）、gson 已 keep。只留名、不增代码。
# 审码：GPT 有条件通过、TA 通过（均不建议顺手 keep kotlin Intrinsics；
# 三个涉事 jar 实测只引用 okhttp3/okio/gson，kotlin 引用为 0）。
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class org.jsoup.** { *; }

# ---------- libmpv（dev.jdtech.mpv AAR，JNI） ----------
-keep class dev.jdtech.mpv.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# ---------- Guava（javascriptengine 的 ListenableFuture 依赖） ----------
-dontwarn com.google.common.**
-dontwarn com.google.j2objc.**

# ---------- WebView JS 桥（DrpyBridge.JsBridge，JS 经反射回调） ----------
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# ---------- WorkManager（Worker 按类名调度） ----------
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.ListenableWorker

# ---------- FileProvider ----------
-keep class androidx.core.content.FileProvider { *; }

# ---------- Rhino JS（阅读式 JS 书源，v0.199.0，反射调用多，全 keep） ----------
-keep class org.mozilla.javascript.** { *; }
-dontwarn org.mozilla.javascript.**

# ---------- slf4j（readability4j 的日志门面，v0.202.0 引入；无绑定实现） ----------
# v0.203.0 fix：readability4j 只带 slf4j-api、不带绑定，LoggerFactory.bind()
# 引用的 org.slf4j.impl.StaticLoggerBinder 不存在，release R8 在
# minifyReleaseWithR8 报错致 #393 失败；slf4j-api 无绑定时自动回退 NOP
# 日志，不影响正文提取，故只 dontwarn、不另引绑定包。
-dontwarn org.slf4j.**

# v0.294.24 libtorrent4j JNI
-keep class org.libtorrent4j.** { *; }
-keep class org.libtorrent4j.swig.** { *; }
-keep class org.libtorrent4j.swig.libtorrent_jni { *; }
-keepclassmembers class org.libtorrent4j.swig.libtorrent_jni { *; }
-dontwarn org.libtorrent4j.**

# NanoHTTPD (magnet loopback)
-keep class fi.iki.elonen.** { *; }

# 迅雷引擎 Java 胶水（JNI 回调字段/方法名不能混淆）
-keep class com.xunlei.downloadlib.** { *; }

# ---------- 小说/阅读 UI（v1.2.0：ReaderScreen 单个 @Composable 2350 行，
#   R8 全模式优化后 DEX 寄存器类型冲突，点小说 tab 即 VerifyError 闪退；
#   这几个包的组合函数不让 R8 合并/改名，配合 gradle.properties 关全模式） ----------
-keep class com.movieshell.ui.reader.** { *; }
-keepclassmembers class com.movieshell.ui.reader.** { *; }
-keep class com.movieshell.ui.bookshelf.** { *; }
-keepclassmembers class com.movieshell.ui.bookshelf.** { *; }
-keep class com.movieshell.ui.novel.** { *; }
-keepclassmembers class com.movieshell.ui.novel.** { *; }
