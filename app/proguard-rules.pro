# حيّ على الصلاة — قواعد R8 (ملحوظة 20)
# أرقام السطور في تقارير الأعطال (بتتفك بملف mapping اللي في الـ AAB)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# أسماء الصلوات والاختيارات بتتحفظ في الإعدادات بالاسم (valueOf / name) — منغيّرهاش
-keepclassmembers enum com.hayyalasalah.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}
