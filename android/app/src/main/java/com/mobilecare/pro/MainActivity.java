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
    private CheckBox controlConsent;
    private boolean pendingControl=false;
    private String pending;
    private final Runnable update=new Runnable(){public void run(){
        state.setText(ProjectionService.status);
        start.setEnabled(!ProjectionService.active);
        stop.setEnabled(ProjectionService.active);
        enableControl.setEnabled(!ProjectionService.active);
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
        if(saved!=null){pending=saved.getString("pending");pendingControl=saved.getBoolean("pendingControl",false);folderUri=saved.getParcelable("folderUri");}
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(22),dp(34),dp(22),dp(18));
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        TextView mark=text("MobileCare Pro",28,0xff42d7c4); mark.setGravity(Gravity.CENTER);body.addView(mark);
        body.addView(text("دعم فني محلي · مشاركة الشاشة والتحكم",18,Color.WHITE));
        body.addView(text("ضع دعوة الاتصال القادمة من الكمبيوتر الموثوق. لن يرى الفني شاشتك إلا بعد موافقتك على طلب Android. لا يتم إرسال الصوت أو الرسائل تلقائيًا.",16,0xffb4c5d4));
        invitation=new EditText(this);invitation.setHint("MC1|...");invitation.setTextColor(Color.WHITE);invitation.setHintTextColor(0xff8fa4b9);
        invitation.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        invitation.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);invitation.setMinLines(3);invitation.setMaxLines(5);
        body.addView(invitation,new LinearLayout.LayoutParams(-1,-2));
        enableControl=new Button(this);enableControl.setText("إعداد صلاحية التحكم باللمس");body.addView(enableControl,new LinearLayout.LayoutParams(-1,-2));
        controlConsent=new CheckBox(this);controlConsent.setText("أسمح بالتحكم باللمس لهذا الاتصال فقط");controlConsent.setTextColor(Color.WHITE);controlConsent.setChecked(false);controlConsent.setSaveEnabled(false);body.addView(controlConsent,new LinearLayout.LayoutParams(-1,-2));
        body.addView(text("إذن إمكانية الوصول يتيح للفني النقر والسحب والرجوع والرئيسية أثناء جلسة مرئية توافق عليها فقط. لا يُقرأ نص التطبيقات من خدمة التحكم. لا تدخل بيانات حساسة أثناء المشاركة.",14,0xffb4c5d4));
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
            .setMessage("سيتمكن الكمبيوتر الموثوق من عرض ونسخ وإضافة وإعادة تسمية وحذف الملفات المباشرة في المجلد الذي تختاره فقط. لا تختَر مجلد بيانات حاسة ولا تسمح بالوصول إلا إذا كنت موافقًا.")
            .setNegativeButton("إلغاء",null).setPositiveButton("اختيار المجلد",(a,b)->{
                Intent in=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                startActivityForResult(in,FOLDER);
            }).show());
        start=new Button(this);start.setText("موافقة وبدء مشاركة الشاشة");body.addView(start,new LinearLayout.LayoutParams(-1,-2));
        stop=new Button(this);stop.setText("إيقاف المشاركة");body.addView(stop,new LinearLayout.LayoutParams(-1,-2));
        state=text(ProjectionService.status,16,0xff42d7c4);body.addView(state,new LinearLayout.LayoutParams(-1,-2));
        body.addView(text("ستظهر معلومات الموديل، إصدار النظام، البطارية، التخزين ودقة الشاشة. يمكنك إنهاء المشاركة من التطبيق أو الإشعار في أي وقت. يمكنك إلغاء التحكم بإنهاء الجلسة.",14,0xff92a6bd));
        setContentView(scroll);
        invitation.setSaveEnabled(false);
        start.setOnClickListener(v->begin());
        enableControl.setOnClickListener(v->new AlertDialog.Builder(this)
            .setTitle("إذن التحكم الاختياري")
            .setMessage("يتيح هذا الإذن إرسال نقرات وسحب من كمبيوتر موثوق أثناء جلسة مشاركة الشاشة بعد موافقتك. الخدمة لا تستخرج نصوص التطبيقات. يمكنك رفضه أو إيقافه من إعدادات Android.")
            .setNegativeButton("إلغاء",null)
            .setPositiveButton("فتح إعدادات إمكانية الوصول",(a,b)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).show());
        stop.setOnClickListener(v->{stopService(new Intent(this,ProjectionService.class));state.setText("جارٍ الإيقاف");});
    }
    private void begin(){
        if(ProjectionService.active)return;
        try {
            pending=invitation.getText().toString().trim();Invitation inv=Invitation.parse(pending);
            pendingControl=controlConsent.isChecked() && TouchService.available();
            new AlertDialog.Builder(this).setTitle("هل تثق بهذا الكمبيوتر؟")
                .setMessage("ستشارك الشاشة ومعلومات التشخيص مع "+inv.address+" فقط. "+(pendingControl?"كما ستسمح له بالنقر والسحب والرجوع والرئيسية حتى تنهي هذه الجلسة. تأكد من مشاركة الشاشة بالكامل.":"هذه الجلسة للعرض فقط.")+(folderUri!=null?" سيُسمح كذلك بإدارة وحذف ملفات المجلد الذي اخترته حتى إنهاء الجلسة.":"")+" لا تشارك الدعوة مع أشخاص لا تعرفهم.")
                .setNegativeButton("إلغاء",(a,b)->{pending=null;pendingControl=false;})
                .setPositiveButton(pendingControl?"السماح بالتحكم والمشاركة":"متابعة",(a,b)->{
                    if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
                    }else askProjection();
                }).show();
        } catch(Exception e){state.setText("تحقق من دعوة الاتصال وعنوان الشبكة المحلية.");}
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
            i.putExtra("invitation",pending);i.putExtra("result",result);i.putExtra("data",data);i.putExtra("control",pendingControl && TouchService.available());
            if(folderUri!=null){i.putExtra("folder",folderUri);i.setData(folderUri);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}
            startForegroundService(i);
            folderUri=null;folderLabel.setText("لم يتم اختيار مجلد");
            invitation.setText("");
        }else state.setText("تم إلغاء المشاركة.");
        pending=null;pendingControl=false;controlConsent.setChecked(false);
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(folderUri!=null)out.putParcelable("folderUri",folderUri);if(pending!=null){out.putString("pending",pending);out.putBoolean("pendingControl",pendingControl);}}
    @Override protected void onStart(){super.onStart();ui.post(update);}
    @Override protected void onStop(){ui.removeCallbacks(update);super.onStop();}
}
