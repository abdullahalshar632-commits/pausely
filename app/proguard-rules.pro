# قواعد R8 لتطبيق Pausely.
#
# القاعدة: ممنوع أي `-keep` بعرض حزمة كاملة. التطبيق كله Kotlin/Compose، و
# مفيش reflection على كلاسات المشروع، فالتصغير بيشتغل على الكود كله.
# اللي محتاجينه فعلًا: أسطر الأخطاء تفضل مقروءة في تقارير Play.

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Compose بيحتفظ بالـComposer في التوقيعات؛ التصغير آمن لكن نمنع تحذيرات الـmetadata.
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
