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
    private CheckBox controlConsent, keepAccess;
    private TextView accessStatus;
    private Button disableControl;
    private boolean pendingKeepAccess=false;
    private static final String PRIVACY_URL="https://github.com/aa73826635-boop/MobileCarePro/blob/mobilecare-apk/PRIVACY.md";
    private boolean pendingControl=false;
    private boolean discovering=false;
    private String pending;
    private final Runnable update=new Runnable(){public void run(){
        state.setText(ProjectionService.status);
        start.setEnabled(!ProjectionService.active&&!discovering);
        stop.setEnabled(ProjectionService.active);
        enableControl.setEnabled(!ProjectionService.active);
        boolean enabled=TouchService.available();
        accessStatus.setText(enabled?"صلاحية التحكم: مفعّلة — التحكم يبدأ فقط بعد موافقتك على الجلسة":"صلاحية التحكم: غير مفعّلة");
        accessStatus.setTextColor(enabled?0xff42d7c4:0xffb4c5d4);
        disableControl.setEnabled(!ProjectionService.active && enabled);
        keepAccess.setEnabled(!ProjectionService.active && enabled && controlConsent.isChecked());
        folderButton.setEnabled(!ProjectionService.active);keyboardButton.setEnabled(!ProjectionService.active);
        controlConsent.setEnabled(!ProjectionService.active && TouchService.available());
        if(!TouchService.available())controlConsent.setChecked(false);
        ui.postDelayed(this,500);
    }};
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(8),0,dp(8));return t;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null){pending=saved.getString("pending");pendingControl=saved.getBoolean("pendingControl",false);pendingKeepAccess=saved.getBoolean("pendingKeepAccess",false);folderUri=saved.getParcelable("folderUri");}
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(22),dp(34),dp(22),dp(18));
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        ImageView icon=new ImageView(this);icon.setImageResource(com.mobilecare.pro.R.mipmap.ic_launcher);body.addView(icon,new LinearLayout.LayoutParams(dp(76),dp(76)));
        TextView mark=text("MobileCare Pro | الشرماني تك",24,0xff42d7c4); mark.setGravity(Gravity.CENTER);body.addView(mark);
        body.addView(text("دعم فني محلي · مشاركة الشاشة والتحكم",18,Color.WHITE));
        Button pcButton=new Button(this);pcButton.setText("صيانة الكمبيوتر من الجوال");body.addView(pcButton,new LinearLayout.LayoutParams(-1,-2));
        pcButton.setOnClickListener(v->{if(!ProjectionService.active&&!discovering)startActivity(new Intent(this,PcSupportActivity.class));else Toast.makeText(this,"أوقف مشاركة شاشة الهاتف أولاً",Toast.LENGTH_SHORT).show();});
        body.addView(text("أدخل رمز الدعوة المكوّن من 7 أرقام الظاهر في الكمبيوتر الموثوق. اتصل بنفس شبكة Wi-Fi وقارن بصمة التحقق قبل الموافقة. لن يرى الفني شاشتك إلا بعد موافقتك.",16,0xffb4c5d4));
        invitation=new EditText(this);invitation.setHint("0000000");invitation.setTextColor(Color.WHITE);invitation.setHintTextColor(0xff8fa4b9);
        invitation.setInputType(InputType.TYPE_CLASS_NUMBER);
        invitation.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        invitation.setTextSize(30);invitation.setGravity(Gravity.CENTER);
        invitation.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);invitation.setSingleLine(true);
        body.addView(invitation,new LinearLayout.LayoutParams(-1,-2));
        accessStatus=text("صلاحية التحكم: غير مفعّلة",15,0xffb4c5d4);body.addView(accessStatus);
        enableControl=new Button(this);enableControl.setText("فتح إعدادات إمكانية الوصول");body.addView(enableControl,new LinearLayout.LayoutParams(-1,-2));
        Button restrictedHelp=new Button(this);restrictedHelp.setText("حل مشكلة الإذن المقيّد (Samsung / Android)");body.addView(restrictedHelp,new LinearLayout.LayoutParams(-1,-2));
        restrictedHelp.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("الإعدادات المقيّدة")
            .setMessage("إذا منع Android تفعيل إمكانية الوصول بعد تثبيت APK، يمكنك فتح معلومات التطبيق. إذا ظهر خيار السماح بالإعدادات المقيّدة ضمن القائمة، اتخذ القرار بنفسك بعد قراءة تحذير النظام. ثم ارجع إلى إمكانية الوصول. يمكنك أيضًا استخدام عرض الشاشة دون هذه الصلاحية أو صيانة Windows. لا يغيّر MobileCare إعدادات الأمان تلقائيًا.")
            .setNegativeButton("إلغاء",null).setPositiveButton("معلومات التطبيق",(d,w)->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())))).show());
        disableControl=new Button(this);disableControl.setText("إلغاء صلاحية التحكم");body.addView(disableControl,new LinearLayout.LayoutParams(-1,-2));
        controlConsent=new CheckBox(this);controlConsent.setText("أسمح بالتحكم باللمس لهذا الاتصال فقط");controlConsent.setTextColor(Color.WHITE);controlConsent.setChecked(false);controlConsent.setSaveEnabled(false);body.addView(controlConsent,new LinearLayout.LayoutParams(-1,-2));
        keepAccess=new CheckBox(this);keepAccess.setText("احتفظ بالإذن بعد الجلسة لتجنب تفعيله مجددًا (اختياري)");keepAccess.setTextColor(Color.WHITE);keepAccess.setChecked(false);keepAccess.setSaveEnabled(false);body.addView(keepAccess,new LinearLayout.LayoutParams(-1,-2));
        body.addView(text("Android يعرض تحذير التحكم للمرة الأولى. وافق فقط إذا كنت تثق بالتطبيق. الاحتفاظ بالإذن لا يسمح بالتحكم دون موافقتك على كل جلسة. شاشات الأذونات وإعدادات الأمان يتعامل معها صاحب الجهاز بنفسه.",14,0xffb4c5d4));
        keyboardButton=new Button(this);keyboardButton.setText("إعداد لوحة كتابة MobileCare الاختيارية");body.addView(keyboardButton,new LinearLayout.LayoutParams(-1,-2));
        Button pickKeyboard=new Button(this);pickKeyboard.setText("اختيار لوحة المفاتيح");body.addView(pickKeyboard,new LinearLayout.LayoutParams(-1,-2));
        body.addView(text("الكتابة من الكمبيوتر تحتاج اختيار MobileCare كلوحة مفاتيح. لا تقرأ اللوحة النص الموجود في الحقل، ولا ترسل نصًا إلى حقول كلمات المرور.",14,0xffb4c5d4));
        folderButton=new Button(this);folderButton.setText("اختيار مجلد لنقل وإدارة الملفات (اختياري)");body.addView(folderButton,new LinearLayout.LayoutParams(-1,-2));
        folderLabel=text(folderUri!=null?"تم اختيار مجلد لهذه الجلسة":"لم يتم اختيار مجلد",14,0xff92a6bd);body.addView(folderLabel);
        Button clearFolder=new Button(this);clearFolder.setText("إلغاء اختيار المجلد");body.addView(clearFolder,new LinearLayout.LayoutParams(-1,-2));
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
        start=new Button(this);start.setText("موافقة وبدء مشاركة الشاشة");body.addView(start,new LinearLayout.LayoutParams(-1,-2));
        stop=new Button(this);stop.setText("إيقاف المشاركة");body.addView(stop,new LinearLayout.LayoutParams(-1,-2));
        state=text(ProjectionService.status,16,0xff42d7c4);body.addView(state,new LinearLayout.LayoutParams(-1,-2));
        body.addView(text("ستظهر معلومات الموديل، إصدار النظام، البطارية، التخزين ودقة الشاشة. يمكنك إنهاء المشاركة من التطبيق أو الإشعار في أي وقت. يمكنك إلغاء التحكم بإنهاء الجلسة.",14,0xff92a6bd));
        Button privacy=new Button(this);privacy.setText("سياسة الخصوصية");body.addView(privacy,new LinearLayout.LayoutParams(-1,-2));
        privacy.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("سياسة الخصوصية")
            .setMessage("تُرسل الشاشة ومعلومات الجهاز والمجلد المختار (عند السماح) إلى الكمبيوتر الذي تختاره على الشبكة المحلية عبر HTTPS. لا خادم سحابي ولا إعلانات أو تحليلات. التحكم مرتبط بموافقتك على كل جلسة. لا تُقرأ نصوص التطبيقات عبر خدمة إمكانية الوصول. الدعم: aa73826635@gmail.com")
            .setNegativeButton("إغلاق",null).setPositiveButton("قراءة السياسة الكاملة",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(PRIVACY_URL)));}catch(Exception e){Toast.makeText(this,PRIVACY_URL,Toast.LENGTH_LONG).show();}}).show());
        Button developer=new Button(this);developer.setText("المطوّر والتواصل — الشرماني تك");body.addView(developer,new LinearLayout.LayoutParams(-1,-2));
        developer.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("الشرماني تك — MobileCare Pro")
            .setItems(new String[]{"الهاتف: +966547435058","واتساب: +966547435058","سناب: br_7720","تيك توك: br_7720","البريد: aa73826635@gmail.com"},(d,n)->{
                String[] links={"tel:+966547435058","https://wa.me/966547435058","https://www.snapchat.com/add/br_7720","https://www.tiktok.com/@br_7720","mailto:aa73826635@gmail.com"};
                try{startActivity(new Intent(n==0?Intent.ACTION_DIAL:Intent.ACTION_VIEW,Uri.parse(links[n])));}catch(Exception e){Toast.makeText(this,"لا يوجد تطبيق لفتح الرابط",Toast.LENGTH_SHORT).show();}
            }).setNegativeButton("إغلاق",null).show());
        setContentView(scroll);
        if(Build.VERSION.SDK_INT>=30){scroll.setOnApplyWindowInsetsListener((view,insets)->{android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());view.setPadding(safe.left,safe.top,safe.right,safe.bottom);return insets;});scroll.requestApplyInsets();}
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
    private void begin(){
        if(ProjectionService.active||discovering)return;
        final String code;
        try{code=Invitation.normalizeCode(invitation.getText().toString());}
        catch(Exception e){state.setText("أدخل رمز الدعوة المكوّن من 7 أرقام.");invitation.setError("7 أرقام فقط");return;}
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(invitation.getWindowToken(),0);
        discover(code,null);
    }
    private void discover(String code,String ip){
        if(discovering||ProjectionService.active)return;
        discovering=true;start.setEnabled(false);state.setText("جارٍ البحث عن الكمبيوتر على الشبكة المحلية...");
        new Thread(()->{
            List<Invitation> result;
            try{result=Discovery.find(code,ip);}catch(Exception e){result=java.util.Collections.emptyList();}
            final List<Invitation> candidates=result;
            ui.post(()->{
                discovering=false;if(isFinishing()||isDestroyed()||ProjectionService.active)return;
                start.setEnabled(true);
                if(candidates.isEmpty()){
                    state.setText("لم يتم العثور على الكمبيوتر. تأكد من Wi-Fi والرمز النشط.");
                    new AlertDialog.Builder(this).setTitle("لم يتم العثور على الكمبيوتر")
                        .setMessage("تأكد من تشغيل MobileCare Pro 0.8 على الكمبيوتر والشبكة المحلية نفسها والسماح له في جدار حماية الشبكة الخاصة. يمكنك إعادة البحث أو إدخال عنوان الكمبيوتر إذا منع الموجّه الاكتشاف التلقائي. رمز الدعوة يبقى 7 أرقام.")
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
        EditText ip=new EditText(this);ip.setHint("192.168.1.10");ip.setSingleLine(true);ip.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);ip.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        new AlertDialog.Builder(this).setTitle("عنوان الكمبيوتر المحلي").setMessage("أدخل عنوان IP الظاهر في برنامج الكمبيوتر، بدون رقم المنفذ.").setView(ip).setNegativeButton("إلغاء",null)
            .setPositiveButton("بحث",(d,w)->{String host=ip.getText().toString().trim();if(!Invitation.localAddress(host)){state.setText("عنوان IP المحلي غير صالح.");return;}discover(code,host);}).show();
    }
    private void confirmComputer(Invitation inv){
        if(ProjectionService.active)return;
        pendingControl=controlConsent.isChecked()&&TouchService.available();pendingKeepAccess=pendingControl&&keepAccess.isChecked();
        // The advertised identity is not trusted until the user compares the
        // fingerprint from the actual PC. The complete certificate is then pinned.
        new AlertDialog.Builder(this).setTitle("تحقق من هوية الكمبيوتر")
            .setMessage("العنوان: "+inv.address+"\nبصمة التحقق: "+inv.verification()+"\nقارن البصمة بالبصمة الظاهرة في برنامج الكمبيوتر. لا توافق إذا اختلفت. لن يُرسل رمز الدعوة إلا عبر الاتصال المشفّر بعد موافقتك.\n\nستشارك الشاشة ومعلومات التشخيص مع هذا الكمبيوتر فقط. "+(pendingControl?"ستسمح له بالنقر والسحب والرجوع والرئيسية حتى تنهي الجلسة. تأكد من مشاركة الشاشة بالكامل. "+(pendingKeepAccess?"سيبقى إذن إمكانية الوصول مفعّلًا، دون جلسة تحكم، حتى تلغيه.":"سيُوقف إذن إمكانية الوصول عند نهاية الجلسة."):"هذه الجلسة للعرض فقط.")+(folderUri!=null?" سيُسمح كذلك بإدارة وحذف ملفات المجلد المختار حتى إنهاء الجلسة.":""))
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
            i.putExtra("invitation",pending);i.putExtra("result",result);i.putExtra("data",data);i.putExtra("control",pendingControl && TouchService.available());i.putExtra("keepAccess",pendingKeepAccess);
            if(folderUri!=null){i.putExtra("folder",folderUri);i.setData(folderUri);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}
            startForegroundService(i);
            folderUri=null;folderLabel.setText("لم يتم اختيار مجلد");
            invitation.setText("");
        }else state.setText("تم إلغاء المشاركة.");
        pending=null;pendingControl=false;pendingKeepAccess=false;controlConsent.setChecked(false);keepAccess.setChecked(false);
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(folderUri!=null)out.putParcelable("folderUri",folderUri);if(pending!=null){out.putString("pending",pending);out.putBoolean("pendingControl",pendingControl);out.putBoolean("pendingKeepAccess",pendingKeepAccess);}}
    @Override protected void onStart(){super.onStart();ui.post(update);}
    @Override protected void onStop(){ui.removeCallbacks(update);super.onStop();}
}
