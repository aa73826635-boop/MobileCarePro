package com.mobilecare.pro;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.projection.MediaProjectionManager;
import android.media.projection.MediaProjectionConfig;
import android.provider.Settings;
import android.net.Uri;
import android.view.inputmethod.InputMethodManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.InputFilter;
import java.util.List;
import android.view.Gravity;
import android.widget.*;

public final class MainActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private static final int CAPTURE=100, NOTIFY=101, FOLDER=102;
    private Uri folderUri;
    private Button folderButton, keyboardButton;
    private TextView folderLabel;
    private EditText invitation;
    private TextView state;
    private Button start,stop,enableControl;
    private CheckBox controlConsent, keepAccess, keyboardConsent;
    private Button directButton, pcButton, pickKeyboard, clearFolder, onlineButton, paletteButton;
    private TextView keyboardStatus, networkStatus;
    private boolean pendingKeyboard;
    private TextView accessStatus;
    private Button disableControl;
    private boolean pendingKeepAccess=false;
    private static final String PRIVACY_URL="https://github.com/aa73826635-boop/MobileCarePro/blob/mobilecare-v011-ultimate/PRIVACY.md";
    private boolean pendingControl=false;
    private boolean discovering=false;
    private String pending;
    private String lastServiceStatus="";
    private final Runnable update=new Runnable(){public void run(){
        if(ProjectionService.active || !discovering && !ProjectionService.status.equals(lastServiceStatus)){state.setText(ProjectionService.status);lastServiceStatus=ProjectionService.status;networkStatus.setText(ProjectionService.status);}
        start.setEnabled(!ProjectionService.active&&!discovering);
        paletteButton.setEnabled(!ProjectionService.active&&!discovering&&pending==null);
        directButton.setEnabled(!ProjectionService.active&&!discovering);pcButton.setEnabled(!ProjectionService.active&&!discovering);
        onlineButton.setEnabled(!ProjectionService.active&&!discovering);
        stop.setEnabled(ProjectionService.active);stop.setVisibility(ProjectionService.active?android.view.View.VISIBLE:android.view.View.GONE);
        enableControl.setEnabled(!ProjectionService.active&&!discovering);
        boolean enabled=TouchService.available();
        accessStatus.setText(enabled?"صلاحية التحكم: مفعّلة — التحكم يبدأ فقط بعد موافقتك على الجلسة":"صلاحية التحكم: غير مفعّلة");
        accessStatus.setTextColor(enabled?0xff42d7c4:0xffb4c5d4);
        disableControl.setEnabled(!ProjectionService.active && !discovering && enabled);
        keepAccess.setEnabled(!ProjectionService.active && !discovering && enabled && controlConsent.isChecked());
        folderButton.setEnabled(!ProjectionService.active&&!discovering);clearFolder.setEnabled(!ProjectionService.active&&!discovering&&folderUri!=null);
        boolean keyboardSelected=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)!=null && Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD).startsWith(getPackageName()+"/");
        keyboardStatus.setText(keyboardSelected?"لوحة MobileCare مختارة":"لوحة MobileCare غير مختارة");
        keyboardButton.setEnabled(!ProjectionService.active&&!discovering);pickKeyboard.setEnabled(!ProjectionService.active&&!discovering);
        keyboardConsent.setEnabled(!ProjectionService.active&&!discovering&&controlConsent.isChecked()&&keyboardSelected);if(!keyboardConsent.isEnabled()&&!ProjectionService.active&&!discovering)keyboardConsent.setChecked(false);
        controlConsent.setEnabled(!ProjectionService.active && !discovering && TouchService.available());
        if(!TouchService.available())controlConsent.setChecked(false);
        ui.postDelayed(this,500);
    }};
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(8),0,dp(8));return t;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null){pending=saved.getString("pending");pendingControl=saved.getBoolean("pendingControl",false);pendingKeepAccess=saved.getBoolean("pendingKeepAccess",false);pendingKeyboard=saved.getBoolean("pendingKeyboard",false);folderUri=saved.getParcelable("folderUri");}
        Design d=new Design(this);
        LinearLayout body=d.col();ScrollView scroll=d.root(body);
        LinearLayout hero=d.col();hero.setPadding(d.d(18),d.d(18),d.d(18),d.d(20));hero.setBackground(d.hero());d.add(body,hero,0);
        LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);brand.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_RTL);
        ImageView icon=new ImageView(this);icon.setImageResource(R.mipmap.ic_launcher);icon.setContentDescription("شعار الشرماني تك");brand.addView(icon,new LinearLayout.LayoutParams(d.d(64),d.d(64)));
        LinearLayout labels=d.col();labels.setPadding(d.d(12),0,0,0);brand.addView(labels,new LinearLayout.LayoutParams(0,-2,1));d.add(labels,d.label("الشرماني تك",13,Design.TEAL,true),0);d.add(labels,d.label("MobileCare Pro",24,Design.INK,true),3);d.add(hero,brand,0);
        d.add(hero,d.label("مركز الدعم والصيانة",19,Design.INK,true),15);
        d.add(hero,d.label("اتصال محلي أو عبر الإنترنت • Android "+Build.VERSION.RELEASE+" • الإصدار 0.14 Ultimate",13,Design.MUTED,false),6);
        state=d.label(ProjectionService.status,15,Design.TEAL,true);d.add(hero,state,13);
        paletteButton=d.button(hero,"ألوان الواجهة: "+Design.NAMES[d.palette],false);
        paletteButton.setOnClickListener(v->{
            if(ProjectionService.active||discovering||pending!=null)return;
            new AlertDialog.Builder(this).setTitle("اختر ألوان MobileCare").setSingleChoiceItems(Design.NAMES,d.palette,(dialog,n)->{
                dialog.dismiss();if(n!=d.palette&&!ProjectionService.active&&!discovering&&pending==null){d.savePalette(n);recreate();}
            }).setNegativeButton("إلغاء",null).show();
        });
        d.add(body,d.label("اختر نوع الدعم",20,Design.INK,true),18);
        LinearLayout mode=d.card(body);d.heading(mode,"صيانة الكمبيوتر","عرض مؤشرات Windows وطلب فتح أدوات الصيانة بموافقة صاحب الكمبيوتر. لا تتطلب أذونات الهاتف.");
        pcButton=d.button(mode,"صيانة الكمبيوتر من الجوال",false);
        pcButton.setOnClickListener(v->{if(!ProjectionService.active&&!discovering)startActivity(new Intent(this,PcSupportActivity.class));else Toast.makeText(this,"أوقف مشاركة شاشة الهاتف أولاً",Toast.LENGTH_SHORT).show();});
        LinearLayout lab=d.card(body);d.heading(lab,"مختبر الجهاز","فحص البطارية والتخزين والحساسات والشاشة واللمس والصوت والكاميرا، محليًا.");
        d.button(lab,"تشخيص الجهاز",true).setOnClickListener(v->startActivity(new Intent(this,DiagnosticsActivity.class)));
        LinearLayout online=d.card(body);d.heading(online,"اتصال عبر الإنترنت","رمز دعوة من 7 أرقام دون معرفة عنوان IP. نسخة تجريبية لعرض الشاشة المشفّر فقط.");
        onlineButton=d.button(online,"اتصال عبر الإنترنت",true);
        onlineButton.setOnClickListener(v->{if(!ProjectionService.active&&!discovering)startActivity(new Intent(this,OnlineActivity.class));});
        LinearLayout connect=d.card(body);d.heading(connect,"مشاركة شاشة الهاتف","اختر الميزات المطلوبة أدناه، ثم اربط الكمبيوتر باستخدام رمز الدعوة.");
        invitation=d.field("0000000",true);invitation.setInputType(InputType.TYPE_CLASS_NUMBER);invitation.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});d.add(connect,invitation,12);
        TextView explain=d.label("رمز الدعوة 7 أرقام • استخدم رمزاً نشطاً من برنامج الكمبيوتر",13,Design.MUTED,false);d.add(connect,explain,5);
        d.add(body,d.label("اختر الأذونات والميزات",20,Design.INK,true),18);
        LinearLayout screen=d.card(body);d.heading(screen,"عرض الشاشة","الوظيفة الأساسية لجلسة الهاتف. يطلب Android موافقتك قبل كل مشاركة. لا تسجيل صوتي.");
        TextView screenBadge=d.label("مطلوب لجلسة الهاتف",13,Design.TEAL,true);d.add(screen,screenBadge,8);
        LinearLayout touch=d.card(body);d.heading(touch,"التحكم باللمس","اختياري • نقر وسحب والرجوع والرئيسية أثناء جلسة توافق عليها.");
        accessStatus=d.label("",13,Design.MUTED,true);d.add(touch,accessStatus,8);
        enableControl=d.button(touch,"فتح إعدادات إمكانية الوصول",false);
        Button restrictedHelp=d.button(touch,"مساعدة: الإذن المقيّد",false);
        restrictedHelp.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("الإعدادات المقيّدة")
            .setMessage("إذا منع Android تفعيل إمكانية الوصول بعد تثبيت APK، يمكنك فتح معلومات التطبيق. إذا ظهر خيار السماح بالإعدادات المقيّدة ضمن القائمة، اتخذ القرار بنفسك بعد قراءة تحذير النظام. ثم ارجع إلى إمكانية الوصول. يمكنك أيضًا استخدام عرض الشاشة دون هذه الصلاحية أو صيانة Windows. لا يغيّر MobileCare إعدادات الأمان تلقائيًا.")
            .setNegativeButton("إلغاء",null).setPositiveButton("معلومات التطبيق",(dialog,w)->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())))).show());

        controlConsent=d.check("السماح بالتحكم لهذه الجلسة فقط");d.add(touch,controlConsent,6);
        keepAccess=d.check("الاحتفاظ بالإذن بعد انتهاء الجلسة (اختياري)");d.add(touch,keepAccess,0);
        disableControl=d.button(touch,"إلغاء صلاحية التحكم",false);
        LinearLayout key=d.card(body);d.heading(key,"الكتابة من الكمبيوتر","اختياري • تتطلب إذن التحكم ولوحة MobileCare. لا تقرأ النص الموجود أو كلمات المرور.");
        keyboardStatus=d.label("لوحة MobileCare غير مختارة",13,Design.MUTED,true);d.add(key,keyboardStatus,8);
        keyboardButton=d.button(key,"إعداد لوحة الكتابة",false);
        pickKeyboard=d.button(key,"اختيار لوحة المفاتيح",false);
        keyboardConsent=d.check("السماح بالكتابة لهذه الجلسة فقط");d.add(key,keyboardConsent,6);
        LinearLayout files=d.card(body);d.heading(files,"نقل وإدارة الملفات","اختياري • السماح بملفات مجلد تختاره أنت فقط، بما في ذلك الإضافة وإعادة التسمية والحذف.");
        folderLabel=d.label(folderUri!=null?"تم اختيار مجلد لهذه الجلسة":"لم يتم اختيار مجلد",13,Design.TEAL,true);d.add(files,folderLabel,8);
        folderButton=d.button(files,"اختيار المجلد",false);
        clearFolder=d.button(files,"إلغاء اختيار المجلد",false);
        clearFolder.setOnClickListener(v->{if(!ProjectionService.active){folderUri=null;folderLabel.setText("لم يتم اختيار مجلد");}});
        keyboardButton.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        pickKeyboard.setOnClickListener(v->((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        folderButton.setOnClickListener(v->new AlertDialog.Builder(this)
            .setTitle("صلاحية الملفات لهذه الجلسة")
            .setMessage("سيتمكن الكمبيوتر الموثوق من عرض ونسخ وإضافة وإعادة تسمية وحذف الملفات المباشرة في المجلد الذي تختاره فقط. لا تختَر مجلد بيانات حساسة ولا تسمح بالوصول إلا إذا كنت موافقًا.")
            .setNegativeButton("إلغاء",null).setPositiveButton("اختيار المجلد",(a,b)->{
                Intent in=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                startActivityForResult(in,FOLDER);
            }).show());

        LinearLayout actions=d.col();actions.setBackground(d.shape(Design.CARD,16,Design.LINE));actions.setPadding(d.d(12),d.d(4),d.d(12),d.d(8));
        networkStatus=d.label("اتصل بنفس شبكة Wi-Fi أو Ethernet المحلية.",13,Design.MUTED,false);d.add(actions,networkStatus,7);
        LinearLayout actionRow=new LinearLayout(this);actionRow.setOrientation(LinearLayout.HORIZONTAL);actionRow.setGravity(Gravity.CENTER);actionRow.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_RTL);d.add(actions,actionRow,4);
        start=d.button("بحث تلقائي",true);directButton=d.button("اتصال مباشر",false);
        LinearLayout.LayoutParams first=new LinearLayout.LayoutParams(0,-2,1);first.setMargins(d.d(4),0,d.d(4),0);actionRow.addView(start,first);LinearLayout.LayoutParams second=new LinearLayout.LayoutParams(0,-2,1);second.setMargins(d.d(4),0,d.d(4),0);actionRow.addView(directButton,second);
        directButton.setOnClickListener(v->{String c=readCode();if(c!=null)manualSearch(c);});
        stop=d.button(actions,"إيقاف المشاركة",false);stop.setTextColor(Design.RED);
        LinearLayout about=d.card(body);d.heading(about,"الدعم والتواصل","الشرماني تك • +966547435058 • br_7720");
        Button privacy=d.button(about,"سياسة الخصوصية",false);
        privacy.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("سياسة الخصوصية")
            .setMessage("تُرسل الشاشة ومعلومات الجهاز والمجلد المختار (عند السماح) إلى الكمبيوتر الذي تختاره على الشبكة المحلية عبر HTTPS. في وضع الإنترنت، تُمرر صور الشاشة المشفرة عبر خادم Render دون ملف تعريف أو تخزين دائم. لا إعلانات أو تحليلات. التحكم مرتبط بموافقتك على كل جلسة. لا تُقرأ نصوص التطبيقات عبر خدمة إمكانية الوصول. الدعم: aa73826635@gmail.com")
            .setNegativeButton("إغلاق",null).setPositiveButton("قراءة السياسة الكاملة",(dialog,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(PRIVACY_URL)));}catch(Exception e){Toast.makeText(this,PRIVACY_URL,Toast.LENGTH_LONG).show();}}).show());

        Button developer=d.button(about,"معلومات المطوّر",false);
        developer.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("الشرماني تك — MobileCare Pro")
            .setItems(new String[]{"الهاتف: +966547435058","واتساب: +966547435058","سناب: br_7720","تيك توك: br_7720","البريد: aa73826635@gmail.com"},(dialog,n)->{
                String[] links={"tel:+966547435058","https://wa.me/966547435058","https://www.snapchat.com/add/br_7720","https://www.tiktok.com/@br_7720","mailto:aa73826635@gmail.com"};
                try{startActivity(new Intent(n==0?Intent.ACTION_DIAL:Intent.ACTION_VIEW,Uri.parse(links[n])));}catch(Exception e){Toast.makeText(this,"لا يوجد تطبيق لفتح الرابط",Toast.LENGTH_SHORT).show();}
            }).setNegativeButton("إغلاق",null).show());

        LinearLayout shell=d.col();shell.setBackgroundColor(d.color(Design.BG));shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));shell.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        if(Build.VERSION.SDK_INT>=30){scroll.setOnApplyWindowInsetsListener(null);shell.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets safe=in.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());v.setPadding(safe.left,safe.top,safe.right,safe.bottom);return in;});shell.requestApplyInsets();}
        setContentView(shell);
        body.setFocusableInTouchMode(true);body.requestFocus();
        invitation.setSaveEnabled(false);
        start.setOnClickListener(v->begin());
        enableControl.setOnClickListener(v->new AlertDialog.Builder(this)
            .setTitle("إفصاح وموافقة: إمكانية الوصول")
            .setMessage("MobileCare Pro يستخدم خدمة إمكانية الوصول لتنفيذ نقرات وسحب وأزرار الرجوع والرئيسية التي يرسلها الكمبيوتر الذي اخترته، أثناء مشاركة شاشة توافق عليها فقط. يتعرف محليًا على اسم حزمة النافذة الحالية لتقييد التحكم في واجهات الأمان، ولا يرسل اسم الحزمة أو محتوى عقد واجهة التطبيقات أو كلمات المرور. لا يتيح هذا الإذن التحكم في الخلفية دون جلسة. Android سيعرض تحذيرًا أمنيًا؛ اقرأه وفعّل الخدمة بنفسك إن وافقت. تستطيع الرفض أو إلغاء الإذن في أي وقت.")
            .setNegativeButton("لا أوافق",null)
            .setPositiveButton("أوافق، فتح الإعدادات",(a,b)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).show());
        disableControl.setOnClickListener(v->{TouchService.disableAfterSession();controlConsent.setChecked(false);keepAccess.setChecked(false);});
        stop.setOnClickListener(v->{stopService(new Intent(this,ProjectionService.class));state.setText("جارٍ الإيقاف");});
    }
    private String readCode(){
        try{return Invitation.normalizeCode(invitation.getText().toString());}catch(Exception e){state.setText("أدخل رمز الدعوة المكوّن من 7 أرقام.");networkStatus.setText("أدخل رمز الدعوة المكوّن من 7 أرقام.");invitation.setError("7 أرقام فقط");invitation.requestFocus();return null;}
    }
    private void begin(){
        if(ProjectionService.active||discovering)return;
        final String code=readCode();if(code==null)return;
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(invitation.getWindowToken(),0);
        discover(code,null);
    }
    private void discover(String code,String ip){
        if(discovering||ProjectionService.active)return;
        discovering=true;start.setEnabled(false);state.setText("جارٍ البحث عن الكمبيوتر على الشبكة المحلية...");networkStatus.setText("جارٍ اكتشاف أجهزة الشبكة...");
        new Thread(()->{
            List<Invitation> result;
            try{result=Discovery.find(code,ip);}catch(Exception e){result=java.util.Collections.emptyList();}
            final List<Invitation> candidates=result;
            ui.post(()->{
                discovering=false;if(isFinishing()||isDestroyed()||ProjectionService.active)return;
                start.setEnabled(true);
                if(candidates.isEmpty()){
                    state.setText("لم يتم العثور على الكمبيوتر. تأكد من Wi-Fi والرمز النشط.");networkStatus.setText("لم يصل رد الاكتشاف. استخدم الاتصال المباشر بعنوان LAN والبصمة.");
                    new AlertDialog.Builder(this).setTitle("لم يتم العثور على الكمبيوتر")
                        .setMessage("تأكد من تشغيل برنامج MobileCare على الكمبيوتر وإنشاء رمز جديد. يجب أن يكون الجهازان على الشبكة المحلية نفسها. إذا منع الموجّه البحث التلقائي، استخدم الاتصال المباشر بعنوان LAN والمنفذ وبصمة التحقق من الكمبيوتر. لا تُعطّل جدار الحماية.")
                        .setNegativeButton("إلغاء",null).setNeutralButton("إعادة البحث",(a,b)->discover(code,null))
                        .setPositiveButton("بحث بعنوان الكمبيوتر",(a,b)->manualSearch(code)).show();
                } else if(candidates.size()==1)confirmComputer(candidates.get(0));
                else {
                    String[] labels=new String[candidates.size()];
                    for(int i=0;i<labels.length;i++){Invitation inv=candidates.get(i);labels[i]=inv.address+" · "+inv.verification();}
                    new AlertDialog.Builder(this).setTitle("اختر الكمبيوتر الموثوق").setItems(labels,(a,b)->confirmComputer(candidates.get(b))).setNegativeButton("إلغاء",null).show();
                }
            });
        },"mobilecare-discovery").start();
    }
    private void manualSearch(String code){
        DirectDialog.show(this,(host,label)->{
            if(discovering||ProjectionService.active)return;
            discovering=true;state.setText("جارٍ فحص الاتصال المباشر...");networkStatus.setText("التحقق من عنوان الكمبيوتر وبصمته...");
            new Thread(()->{Invitation found=null;String failure="";try{found=DirectConnection.find(code,host,label);}catch(java.security.cert.CertificateException|javax.net.ssl.SSLHandshakeException e){failure="البصمة أو عنوان شهادة الكمبيوتر لا يطابقان. انسخهما مجدداً من الكمبيوتر.";}catch(Exception e){failure="تعذر الاتصال بالعنوان والمنفذ. تحقق من الشبكة المحلية وجدار الحماية والبرنامج."; }
                final Invitation candidate=found;final String message=failure;
                ui.post(()->{discovering=false;if(isFinishing()||isDestroyed()||ProjectionService.active)return;
                    if(candidate!=null){state.setText("تم العثور على الكمبيوتر");networkStatus.setText("تم التحقق من شهادة الاتصال");confirmComputer(candidate);}
                    else{state.setText(message);networkStatus.setText(message);new AlertDialog.Builder(this).setTitle("تعذر الاتصال المباشر").setMessage(message).setNegativeButton("إغلاق",null).setPositiveButton("تعديل العنوان",(a,b)->manualSearch(code)).show();}
                });
            },"mobilecare-direct").start();
        });
    }
    private void confirmComputer(Invitation inv){
        if(ProjectionService.active)return;
        pendingControl=controlConsent.isChecked()&&TouchService.available();pendingKeepAccess=pendingControl&&keepAccess.isChecked();String selected=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);pendingKeyboard=pendingControl&&keyboardConsent.isChecked()&&selected!=null&&selected.startsWith(getPackageName()+"/");
        // The advertised identity is not trusted until the user compares the
        // fingerprint from the actual PC. The complete certificate is then pinned.
        new AlertDialog.Builder(this).setTitle("تحقق من هوية الكمبيوتر")
            .setMessage("العنوان: "+inv.address+"\nبصمة التحقق: "+inv.verification()+"\nقارن البصمة بالبصمة الظاهرة في برنامج الكمبيوتر. لا توافق إذا اختلفت. لن يُرسل رمز الدعوة إلا عبر الاتصال المشفّر بعد موافقتك.\n\nستشارك الشاشة ومعلومات التشخيص مع هذا الكمبيوتر فقط. "+(pendingControl?"ستسمح له بالنقر والسحب والرجوع والرئيسية حتى تنهي الجلسة. تأكد من مشاركة الشاشة بالكامل. "+(pendingKeepAccess?"سيبقى إذن إمكانية الوصول مفعّلًا، دون جلسة تحكم، حتى تلغيه.":"سيُوقف إذن إمكانية الوصول عند نهاية الجلسة."):"هذه الجلسة للعرض فقط.")+(pendingKeyboard?" ستسمح كذلك بالكتابة بواسطة لوحة MobileCare.":"")+(folderUri!=null?" سيُسمح كذلك بإدارة وحذف ملفات المجلد المختار حتى إنهاء الجلسة.":""))
            .setNegativeButton("إلغاء",(a,b)->{pending=null;pendingControl=false;})
            .setPositiveButton("البصمة مطابقة، متابعة",(a,b)->{
                pending=inv.serialize();
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
                else askProjection();
            }).show();
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r==NOTIFY){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)askProjection();else{pending=null;state.setText("السماح بالإشعارات مطلوب لزر الإيقاف المرئي.");}}
    }
    private void askProjection(){
        MediaProjectionManager m=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        if(pendingControl && Build.VERSION.SDK_INT>=34)
            startActivityForResult(m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()),CAPTURE);
        else startActivityForResult(m.createScreenCaptureIntent(),CAPTURE);
    }
    @Override protected void onActivityResult(int r,int result,Intent data){
        super.onActivityResult(r,result,data);
        if(r==FOLDER){
            if(result==RESULT_OK && data!=null && data.getData()!=null){
                int grant=data.getFlags();
                if((grant&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0&&(grant&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=0){
                    folderUri=data.getData();folderLabel.setText("تم اختيار مجلد لهذه الجلسة.");
                }else{folderUri=null;folderLabel.setText("لم تُمنح صلاحيات قراءة وكتابة المجلد.");}
            }return;
        }
        if(r!=CAPTURE)return;
        if(result==RESULT_OK && data!=null && pending!=null){
            Intent i=new Intent(this,ProjectionService.class);
            i.putExtra("invitation",pending);i.putExtra("result",result);i.putExtra("data",data);i.putExtra("control",pendingControl && TouchService.available());i.putExtra("keepAccess",pendingKeepAccess);i.putExtra("keyboard",pendingKeyboard);
            if(folderUri!=null){i.putExtra("folder",folderUri);i.setData(folderUri);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
            folderUri=null;folderLabel.setText("لم يتم اختيار مجلد");
            invitation.setText("");
        }else state.setText("تم إلغاء المشاركة.");
        pending=null;pendingControl=false;pendingKeepAccess=false;pendingKeyboard=false;controlConsent.setChecked(false);keepAccess.setChecked(false);keyboardConsent.setChecked(false);
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(folderUri!=null)out.putParcelable("folderUri",folderUri);if(pending!=null){out.putString("pending",pending);out.putBoolean("pendingControl",pendingControl);out.putBoolean("pendingKeepAccess",pendingKeepAccess);out.putBoolean("pendingKeyboard",pendingKeyboard);}}
    @Override protected void onStart(){super.onStart();ui.post(update);}
    @Override protected void onStop(){ui.removeCallbacks(update);super.onStop();}
}
