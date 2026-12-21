# سياسة خصوصية MobileCare Pro | الشرماني تك

**آخر تحديث: 21 ديسمبر 2026**  
**التطبيق:** MobileCare Pro (`com.mobilecare.pro`)  
**الجهة المطوّرة:** الشرماني تك  
**للتواصل:** [aa73826635@gmail.com](mailto:aa73826635@gmail.com) · الهاتف +966547435058 · سناب شات وتيك توك: br_7720

## ما الذي يفعله التطبيق؟
MobileCare Pro أداة دعم فني للأجهزة التي يملكها المستخدم أو لديه تفويض لصيانتها. ينشئ التطبيق جلسة اتصال محلية مع برنامج Windows الذي يختاره صاحب الجوال عبر دعوة اقتران من سبعة أرقام، صالحة لمرة واحدة ولمدة ثلاث دقائق. لا يتاح عرض الشاشة أو التحكم إلا بعد موافقات المستخدم. لا توجد خدمة سحابية للتطبيق ولا إنشاء حساب أو إعلانات أو مكتبات تتبع وتحليلات في الإصدار الحالي.

## البيانات والأذونات
- **مشاركة الشاشة:** بعد موافقة Android، يرسل التطبيق صور الشاشة إلى الكمبيوتر المقترن لتقديم الدعم الفني. قد تظهر معلومات شخصية مما يعرضه المستخدم؛ تجنب مشاركة محتوى حساس. لا يلتقط التطبيق الصوت.
- **تشخيص الجهاز:** يرسل اسم الشركة والموديل وإصدار Android ومستوى البطارية وحالة الشحن وسعة التخزين والمساحة المتاحة وأبعاد الشاشة إلى الكمبيوتر المقترن أثناء الجلسة.
- **إمكانية الوصول (AccessibilityService):** اختيارية؛ تُستخدم لتنفيذ نقرات وسحب وأزرار رجوع ورئيسية يطلبها الفني خلال الجلسة التي وافق عليها المستخدم. لا تهيئ الخدمة صلاحية قراءة محتوى عقد واجهة التطبيقات. تحتفظ محليًا باسم حزمة آخر نافذة لتقييد التحكم في واجهات الأمان المعروفة، ولا ترسل اسم الحزمة إلى الكمبيوتر. يجب على المستخدم تفعيل الصلاحية عبر إعدادات Android بنفسه. إذا اختار الاحتفاظ بالإذن بعد الجلسة، تظل الخدمة مفعلة ولكنها لا تنفذ أوامر عن بعد دون جلسة جديدة وموافقة جديدة. يمكن إلغاؤها من التطبيق أو إعدادات Android.
- **الكتابة:** لوحة إدخال اختيارية تستقبل النص الذي يرسله الكمبيوتر في الجلسة، وتحتاج اختيار اللوحة وتفعيل خيار الكتابة لهذه الجلسة بصورة منفصلة، ولا تسترجع النص الموجود في الحقل وتمنع الإدخال إلى حقول كلمات المرور التي يعرّفها النظام كحقول محمية.
- **الملفات:** عند اختيار مجلد والموافقة، يمكن للكمبيوتر عرض أسماء الملفات المباشرة ونسخها وإضافة الملفات وإعادة تسميتها وحذفها ضمن ذلك المجلد، إلى الحد الذي يسمح به Android، أثناء الجلسة. لا يمنح التطبيق وصولًا عامًا إلى كامل التخزين.
- **الإشعارات وخدمة مشاركة الشاشة الأمامية:** تعرض إشعارًا مستمرًا أثناء المشاركة وزرًا للإيقاف، ولا تستخدم لعرض الإعلانات.
- **الشبكة:** عنوان الكمبيوتر ورمز الاقتران وبصمة شهادة الاتصال تُستخدم لربط الجلسة المحلية والتحقق من الطرف المقصود. يستخدم التطبيق اكتشافًا محليًا للكمبيوتر دون بث رمز الدعوة أو بيانات الشاشة. يقارن المستخدم بصمة التحقق الظاهرة على الكمبيوتر والهاتف، ثم يتم الاتصال عبر HTTPS مع تحقق من بصمة الشهادة. منذ 0.9 يمكن للمستخدم إدخال عنوان IPv4 المحلي والمنفذ وبصمة التحقق الظاهرة على الكمبيوتر يدوياً بدلاً من اكتشاف البث؛ يتحقق التطبيق من الشهادة قبل إرسال رمز الدعوة، ولا يُرسل الرمز إلا بعد الموافقة.

- **وضع صيانة Windows (0.8):** وضع مستقل لقراءة مؤشرات المعالج والذاكرة ومساحة قرص النظام وعدد المعالجات المنطقية ومدة تشغيل الكمبيوتر. تُرسل هذه المؤشرات إلى الهاتف المقترن عبر الشبكة المحلية بعد مطابقة بصمة شهادة الاتصال وموافقة صاحب الكمبيوتر. يمكن للهاتف طلب فتح أدوات Windows المحددة؛ كل طلب يتطلب موافقة محلية مستقلة. لا يتيح هذا الوضع عرض شاشة Windows أو لوحة المفاتيح أو الماوس أو تنفيذ أوامر عامة أو الوصول إلى ملفات الكمبيوتر. ينتهي بعد 15 دقيقة كحد أقصى أو عند الإيقاف، ويمكن إلغاؤه من الطرفين. لا يحتاج هذا الوضع إلى إذن إمكانية الوصول في Android.

## الاستخدام والمشاركة
تستخدم هذه البيانات لتقديم الدعم الفني الذي يطلبه صاحب الجهاز. يتم إرسال البيانات اللازمة مباشرة إلى برنامج الكمبيوتر الذي يختاره المستخدم، وليس إلى خادم تديره الشرماني تك. لا نبيع البيانات أو نستخدمها للإعلان. يمكن للطرف المتصل مشاهدة الشاشة وتصدير الملفات المسموح بها؛ لذلك اتصل فقط بكمبيوتر وشخص موثوقين.

## الاحتفاظ والحذف
تُستخدم بيانات الشاشة والتشخيص والأوامر في ذاكرة الجلسة، وتنتهي صلاحية الاقتران والجلسة. الملفات التي يحفظها صاحب الكمبيوتر أو التي يعدلها الفني تبقى في وجهتها وفق اختيار المستخدم. يمكن للمستخدم إلغاء صلاحيات التطبيق من Android وحذف التطبيق. يمكنه طلب المساعدة أو الاستفسار عن حذف أي بيانات احتفظ بها الطرف مقدم الدعم باستخدام البريد أعلاه. لا يمتلك التطبيق حسابات سحابية للمستخدمين.

## خيارات المستخدم والأمان
يمكن استخدام العرض دون التحكم، ورفض اختيار المجلد أو لوحة الإدخال. يمكن إنهاء الجلسة من داخل التطبيق أو إشعار Android أو الكمبيوتر؛ ويحد التطبيق من مدة الجلسة. لا تشارك دعوة الاتصال مع مجهول، ولا تستخدم التطبيق للتحكم في أجهزة لا تملك تفويضًا لصيانتها.

## التواصل والتغييرات
إذا تغيرت استخدامات الأذونات أو البيانات، نحدث هذه السياسة والإفصاح داخل التطبيق. للاستفسارات المتعلقة بالخصوصية والدعم: [aa73826635@gmail.com](mailto:aa73826635@gmail.com).

---

# Privacy Policy — MobileCare Pro (Sharmani Tech)

**Updated: 21 December 2026.** App ID: `com.mobilecare.pro`. Developer: Sharmani Tech. Contact: [aa73826635@gmail.com](mailto:aa73826635@gmail.com), +966547435058. Snapchat and TikTok: br_7720.

MobileCare Pro provides local, user-authorized device support. A user enters a single-use, seven-digit invitation (valid for three minutes) for a trusted Windows computer and explicitly approves each screen-sharing session. Local discovery advertises no invitation code or screen data. The user compares the displayed verification fingerprint with the trusted computer before connecting. In 0.9, a direct alternative accepts the local IPv4 address, port and displayed verification label, checking the peer certificate before any invitation is sent; confirmation and full certificate pinning remain required. No developer-operated cloud service, accounts, ads, or analytics SDKs are used in this version.

The app transmits screen images and device diagnostics (manufacturer, model, Android version, battery, charging, storage and screen size) to the chosen computer over certificate-pinned HTTPS. Images may contain personal information visible on the screen. The app does not capture audio. An optional, manually enabled AccessibilityService dispatches operator-requested touch gestures, Back and Home during an approved session. The current window package name is retained locally to restrict control in known security-related interfaces; it is not transmitted. The service cannot retrieve accessibility window content. The user can leave the service enabled by choice, but each remote session still requires approval. Users can disable the service at any time. The optional input method accepts remote text only when selected and separately opted into for the session; it does not retrieve existing field text and excludes system-identified password fields. An optional folder selector authorizes direct file listing, transfer, creation, renaming and deletion within the selected folder. Android notifications show when screen sharing is active and provide a stop action.

Version 0.8 includes a separate Windows maintenance mode. Following fingerprint verification and explicit local PC owner approval, the trusted paired phone receives processor utilization, memory, system-drive capacity/free space, logical-processor count and uptime over the local network. The phone may request opening predefined Windows maintenance tools; each request requires separate approval on the PC. This mode does not provide Windows screen sharing, mouse or keyboard input, general command execution or computer file access. A session expires after at most 15 minutes or when stopped, and either endpoint can end it. It does not require Android AccessibilityService.

The app sends phone support session data only to the paired computer and Windows maintenance diagnostics only to the paired phone for requested support. The app does not sell data, advertise, or transmit it to a developer-operated cloud. Session data is held in memory and the session expires; files deliberately saved or modified by the operator remain at their chosen destination. The operator may independently retain data, so users should only connect to trusted computers. Users can reject optional permissions, stop a session, revoke permission in Android Settings, uninstall the app, or contact the developer about privacy concerns. No cloud account deletion process is needed because the app does not create accounts.

Contact: [aa73826635@gmail.com](mailto:aa73826635@gmail.com).
