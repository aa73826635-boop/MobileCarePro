package com.mobilecare.pro;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;

public final class MainActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private static final int CAPTURE=100, NOTIFY=101;
    private EditText invitation;
    private TextView state;
    private Button start,stop;
    private String pending;
    private final Runnable update=new Runnable(){public void run(){
        state.setText(ProjectionService.status);
        start.setEnabled(!ProjectionService.active);
        stop.setEnabled(ProjectionService.active);
        ui.postDelayed(this,500);
    }};
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(8),0,dp(8));return t;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null) pending=saved.getString("pending");
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(22),dp(34),dp(22),dp(18));
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        TextView mark=text("MobileCare Pro",28,0xff42d7c4); mark.setGravity(Gravity.CENTER);body.addView(mark);
        body.addView(text("دعم فني محلي · مشاركة الشاشة",18,Color.WHITE));
        body.addView(text("ضع دعوة الاتصال القادمة من الكمبيوتر الموثوق. لن يرى الفني شاشتك إلا بعد موافقتك على طلب Android. لا يتم إرسال الصوت أو الرسائل تلقائيًا.",16,0xffb4c5d4));
        invitation=new EditText(this);invitation.setHint("MC1|...");invitation.setTextColor(Color.WHITE);invitation.setHintTextColor(0xff8fa4b9);
        invitation.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        invitation.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);invitation.setMinLines(3);invitation.setMaxLines(5);
        body.addView(invitation,new LinearLayout.LayoutParams(-1,-2));
        start=new Button(this);start.setText("موافقة وبدء مشاركة الشاشة");body.addView(start,new LinearLayout.LayoutParams(-1,-2));
        stop=new Button(this);stop.setText("إيقاف المشاركة");body.addView(stop,new LinearLayout.LayoutParams(-1,-2));
        state=text(ProjectionService.status,16,0xff42d7c4);body.addView(state,new LinearLayout.LayoutParams(-1,-2));
        body.addView(text("ستظهر معلومات الموديل، إصدار النظام، البطارية، التخزين ودقة الشاشة. يمكنك إنهاء المشاركة من التطبيق أو الإشعار في أي وقت. لا توجد أوامر تحكم في هذه النسخة.",14,0xff92a6bd));
        setContentView(scroll);
        invitation.setSaveEnabled(false);
        start.setOnClickListener(v->begin());
        stop.setOnClickListener(v->{stopService(new Intent(this,ProjectionService.class));state.setText("جارٍ الإيقاف");});
    }
    private void begin(){
        if(ProjectionService.active)return;
        try {
            pending=invitation.getText().toString().trim();Invitation inv=Invitation.parse(pending);
            new AlertDialog.Builder(this).setTitle("هل تثق بهذا الكمبيوتر؟")
                .setMessage("ستشارك الشاشة ومعلومات التشخيص مع "+inv.address+" فقط. لا تشارك الدعوة مع أشخاص لا تعرفهم.")
                .setNegativeButton("إلغاء",(a,b)->pending=null)
                .setPositiveButton("متابعة",(a,b)->{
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
        startActivityForResult(m.createScreenCaptureIntent(),CAPTURE);
    }
    @Override protected void onActivityResult(int r,int result,Intent data){
        super.onActivityResult(r,result,data);
        if(r!=CAPTURE)return;
        if(result==RESULT_OK && data!=null && pending!=null){
            Intent i=new Intent(this,ProjectionService.class);
            i.putExtra("invitation",pending);i.putExtra("result",result);i.putExtra("data",data);
            startForegroundService(i);
            invitation.setText("");
        }else state.setText("تم إلغاء المشاركة.");
        pending=null;
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(pending!=null)out.putString("pending",pending);}
    @Override protected void onStart(){super.onStart();ui.post(update);}
    @Override protected void onStop(){ui.removeCallbacks(update);super.onStop();}
}
