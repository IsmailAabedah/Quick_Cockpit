# دليل دمج نموذج Baku في Quick Cockpit

## المسار

استخدم نسخة Lite فقط داخل APK:

`app/src/main/assets/vehicle/saipa_quick_rigged_black_roof.glb`

أبقِ `pack__maku.glb` الموجود في المشروع كما هو إلى أن يكتمل اختبار النموذج الجديد. لا تضع نسخة Pro أو ملفات YFT/YTD المصدرية داخل أصول التشغيل.

## الوضع الحالي للمشروع

- الرسم الحالي في `app/src/main/java/com/example/ui/components/QuickVehicleGraphic.kt` هو رسم Compose Canvas مخصص، وليس قارئ GLB.
- شاشة المركبة هي `app/src/main/java/com/example/ui/screens/VehicleDetailsScreen.kt`.
- حالة السيارة موجودة في `app/src/main/java/com/example/model/VehicleModels.kt`.
- توجد حالات حقيقية للأبواب الأربعة والصندوق، والإضاءة، والسرعة، ومصدر السرعة، وTPMS.
- لا توجد حالة غطاء محرك مستقلة ظاهرة في `VehicleState`؛ لا تخترع إشارة CAN لها. يمكن إبقاء فتح الغطاء اختباراً يدوياً/عرضياً إلى أن يثبت مصدر بيانات حقيقي.

## عظام الأبواب والأجزاء المتحركة

| الجزء | عظم الباب | الأبناء |
|---|---|---|
| السائق الأمامي | `door_dside_f` | `window_lf`, `handle_dside_f` |
| الراكب الأمامي | `door_pside_f` | `window_rf`, `handle_pside_f` |
| السائق الخلفي | `door_dside_r` | `window_lr`, `handle_dside_r` |
| الراكب الخلفي | `door_pside_r` | `window_rr`, `handle_pside_r` |
| غطاء المحرك | `bonnet` | — |
| الصندوق الخلفي | `boot` | `reversinglight_l`, `reversinglight_r`, `brakelight_m` |

حرّك عظم الباب الأم، لا قشرة الباب منفردة، كي تتبعه النافذة والمقبض. مقطع فتح الغطاء يستخدم دوران محور X المحلي الموجب، ومقطع الصندوق يستخدم دوران محور X المحلي السالب؛ فضّل مقاطع GLTF المضمّنة بدلاً من إعادة اختراع الزوايا.

## العجلات والإضاءة

- العجلات: `wheel_lf`, `wheel_rf`, `wheel_lr`, `wheel_rr`.
- المصابيح الأمامية: `headlight_l`, `headlight_r`.
- الغمازات: `indicator_lf`, `indicator_rf`, `indicator_lr`, `indicator_rr`.
- الخلفية: `taillight_l`, `taillight_r`.
- الرجوع والفرامل: `reversinglight_l`, `reversinglight_r`, `brakelight_m`.

اربط دوران العجلات بالسرعة الحقيقية مع استمرار الزاوية بين الإطارات الزمنية. اربط الإضاءة بحالات النظام الفعلية، ولا تفترض أن العالي والمنخفض أو كل مناطق العدسة مجسمة كأجزاء مستقلة دون فحص المواد والهندسة.

## قواعد الأداء والسلامة

1. حافظ على Skin واحد و58 joint، وعلى `JOINTS_0` و`WEIGHTS_0` وترتيب joints كما هو.
2. حمّل GLB مرة واحدة وأعد استخدام المشهد؛ أوقف التحديث والرسم حين لا تكون شاشة المركبة ظاهرة.
3. افحص GPU وإصدار OpenGL ES الفعليين في وحدة Android 7.1.2/API 25/ARMv7. لا تفترض ES3.
4. لا تضف محرك عرض أو مكتبة قبل التحقق من توافقها مع الجهاز الفعلي.
5. أبقِ الرسم الحالي كخيار رجوع مؤقت إلى أن ينجح عرض GLB واختبارات الحركة.
6. لا تستخدم بيانات محاكاة في الوضع الحقيقي ولا تربط TPMS أو حساسات الاصطفاف بقيم ثابتة.
7. نفّذ اختبارات الأبواب والغطاء والصندوق والعجلات، ثم اختبارات المشروع الحالية، ثم ابنِ APK واختبر على 952×600.

## مقاطع GLTF

`Open_Driver_Front_Door`, `Open_Passenger_Front_Door`, `Open_Driver_Rear_Door`, `Open_Passenger_Rear_Door`, `Open_Hood`, `Open_Trunk`, `Demo_Open_All_Panels`, `Wheel_Spin_Demo`.

مقاطع GLTF هذه أُنشئت باستخدام عظام YFT الأصلية؛ لم يكن ملف YCD ضمن الملفات المستلمة.
