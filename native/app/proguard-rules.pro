# R8 يصغّر نسخة release. مكتبة Room و Compose و kotlinx تجيب قواعد الحماية الخاصة فيها معها.
# التطبيق ما يستخدم @Serializable ولا reflection غير Room (يحمّل FamilyDb_Impl بالاسم).
# لو طاح التطبيق بعد التصغير بسبب كلاس ناقص، أضف هنا -keep له. اختبار emulator.sh (النسخة المصغّرة) يكشف هذا.
