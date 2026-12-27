# 여보세요 (com.dogyeom.yeoboseyo) ProGuard 규칙
# 리플렉션을 쓰지 않으므로 기본 규칙만으로 충분하다.
-dontwarn org.jetbrains.annotations.**
-keep class com.dogyeom.yeoboseyo.core.** { *; }
