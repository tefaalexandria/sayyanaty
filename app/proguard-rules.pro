# التطبيق مفيهوش reflection ولا serialization، فقواعد AGP وCompose الافتراضية كفاية.
-keep class com.sayyanaty.app.notify.AlarmReceiver { *; }
-keep class com.sayyanaty.app.MainActivity { *; }
-dontwarn org.json.**
-dontwarn javax.annotation.**
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
