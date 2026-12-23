package com.mobilecare.pro;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.*;
import android.view.View;

public class OnlineActivity extends Activity {
    private static final int NOTIFY=201, CAPTURE=202;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private volatile OnlineClient client;
    private volatile boolean cancelled,handed;
    private EditText code;
    private TextView status,label;
    private Button join,approve,stop;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        Design d=new Design(this);LinearLayout body=d.col();setContentView(d.root(body));
        LinearLayout hero=d.card(body);hero.setBackground(d.hero());
        ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);logo.setContentDescription("الشرماني تك");LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(d.d(64),d.d(64));lp.gravity=android.view.Gravity.CENTER;hero.addView(logo,lp);
        d.heading(hero,"MobileCare Pro • 0.15","الشرماني تك | دعم عن بُعد عبر الإنترنت");
        status=d.label("أنشئ دعوة من برنامج الكمبيوتر.",15,Design.TEAL,true);d.add(hero,status,12);
        LinearLayout card=d.card(body);d.heading(card,"رمز الدعوة","أدخل رمز الدعوة المكوّن من 7 أرقام. يعمل على شبكات مختلفة عبر الإنترنت فقط.");
        code=d.field("0000000",true);code.setInputType(InputType.TYPE_CLASS_NUMBER);code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});d.add(card,code,12);
        join=d.button(card,"اتصال عبر الإنترنت",true);
        label=d.label("",20,Design.TEAL,true);label.setTextDirection(View.TEXT_DIRECTION_LTR);d.add(card,label,12);label.setVisibility(View.GONE);
        approve=d.button(card,"رمز التحقق مطابق، أوافق على العرض",true);approve.setVisibility(View.GONE);
        LinearLayout info=d.card(body);d.heading(info,"الأذونات والخصوصية","هذه الجلسة تعرض الشاشة فقط. قارن رمز التحقق مع شخص تعرفه عبر قناة منفصلة. لا تُرسل الشاشة قبل موافقتك وموافقة الكمبيوتر وإذن نظام Android.");
        stop=d.button(info,"إلغاء / إيقاف المشاركة",false);stop.setTextColor(Design.RED);
        join.setOnClickListener(v->begin());approve.setOnClickListener(v->verify());stop.setOnClickListener(v->cancel());
        LinearLayout extras=d.card(body);d.heading(extras,"مختبر الجهاز والمظهر","الفحوصات المحلية لا تتطلب جلسة دعم.");
        d.button(extras,"تشخيص الجهاز والاتصال",false).setOnClickListener(v->startActivity(new Intent(this,DiagnosticsActivity.class)));
        d.button(extras,"اختيار لون التطبيق",false).setOnClickListener(v->{
            if(join.isEnabled()&&!ProjectionService.active)new AlertDialog.Builder(this).setTitle("ألوان التطبيق").setSingleChoiceItems(Design.NAMES,d.palette,(dialog,n)->{d.savePalette(n);dialog.dismiss();recreate();}).setNegativeButton("إلغاء",null).show();
            else Toast.makeText(this,"أنه الجلسة أولاً",Toast.LENGTH_SHORT).show();
        });
        LinearLayout support=d.card(body);d.heading(support,"الشرماني تك","الدعم: +966547435058 • سناب وتيك توك: br_7720");
        d.button(support,"سياسة الخصوصية",false).setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/aa73826635-boop/MobileCarePro/blob/mobilecare-v015-online-only/PRIVACY.md")));}catch(Exception e){Toast.makeText(this,"تعذر فتح الرابط",Toast.LENGTH_SHORT).show();}});
        if(ProjectionService.active){join.setEnabled(false);code.setEnabled(false);status.setText(ProjectionService.status);}
        ui.post(update);
    }
    private final Runnable update=new Runnable(){public void run(){
        if(handed||ProjectionService.active){status.setText(ProjectionService.status);if(!ProjectionService.active)stop.setText("إنهاء والعودة");}else if(!cancelled&&client==null&&!join.isEnabled()&&!code.isEnabled()){/* connection may be pending */}
        ui.postDelayed(this,500);
    }};
    private void begin(){
        if(ProjectionService.active||cancelled||client!=null)return;
        String c;try{c=Invitation.normalizeCode(code.getText().toString());}catch(Exception e){code.setError("7 أرقام فقط");return;}
        join.setEnabled(false);code.setEnabled(false);status.setText("جارٍ الاتصال بالخادم...");
        new Thread(()->{
            try{
                OnlineClient p=OnlineClient.join(c);
                if(cancelled){p.close();return;}
                client=p;
                ui.post(()->{if(cancelled||isFinishing())return;label.setText(p.verification);label.setVisibility(View.VISIBLE);approve.setEnabled(true);approve.setVisibility(View.VISIBLE);status.setText("قارن رمز التحقق الظاهر هنا مع الرمز على الكمبيوتر.");});
            }catch(Exception e){ui.post(()->{if(!cancelled){status.setText("تعذر الوصول إلى الدعوة عبر الإنترنت. تحقق من اتصال الجهازين، وانتظر تشغيل الخادم ثم أعد المحاولة برمز جديد.");join.setEnabled(true);code.setEnabled(true);}});}
        },"online-join").start();
    }
    private void verify(){
        OnlineClient p=client;if(p==null||cancelled)return;
        approve.setEnabled(false);
        new AlertDialog.Builder(this).setTitle("تأكيد هوية الكمبيوتر").setMessage("تأكد من التطابق عبر اتصال موثوق مع الشخص الذي يساعدك. سيشاهد هذا الشخص محتوى الشاشة بعد موافقتك على إذن النظام. لا تسمح بمشاركة معلومات حساسة.")
            .setNegativeButton("إلغاء",(a,b)->approve.setEnabled(true))
            .setOnCancelListener(x->approve.setEnabled(true))
            .setPositiveButton("أوافق",(a,b)->{
                status.setText("في انتظار موافقة الكمبيوتر...");
                new Thread(()->{
                    try{
                        p.approve();long deadline=SystemClock.elapsedRealtime()+170000;
                        while(!cancelled&&SystemClock.elapsedRealtime()<deadline){
                            if(p.paired()){ui.post(()->{if(!cancelled&&!isFinishing())requestCapture();});return;}Thread.sleep(1000);
                        }
                        throw new java.io.IOException("Expired");
                    }catch(Exception e){p.close();ui.post(()->{if(!cancelled){client=null;status.setText("انتهت الدعوة. أنشئ رمزًا جديدًا.");approve.setVisibility(View.GONE);label.setVisibility(View.GONE);join.setEnabled(true);code.setEnabled(true);}});}
                },"online-verify").start();
            }).show();
    }
    private void requestCapture(){
        if(ProjectionService.active){cancel();return;}
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
        else projection();
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r==NOTIFY){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)projection();else cancel();}
    }
    private void projection(){
        status.setText("وافق على مشاركة الشاشة من نافذة نظام Android.");
        startActivityForResult(((MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(),CAPTURE);
    }
    @Override protected void onActivityResult(int r,int result,Intent data){
        super.onActivityResult(r,result,data);
        if(r!=CAPTURE)return;
        OnlineClient p=client;
        if(result!=RESULT_OK||data==null||p==null||cancelled||ProjectionService.active||!OnlineClient.offer(p)){cancel();return;}
        Intent i=new Intent(this,ProjectionService.class);i.putExtra("online",true);i.putExtra("result",result);i.putExtra("data",data);
        try{if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);handed=true;status.setText("جارٍ بدء المشاركة...");}
        catch(Exception e){OnlineClient.discard(p);cancel();}
    }
    private void cancel(){
        cancelled=true;
        if(handed||ProjectionService.active){stopService(new Intent(this,ProjectionService.class));}
        else {OnlineClient p=client;if(p!=null)new Thread(p::close,"online-close").start();}
        finish();
    }
    @Override protected void onDestroy(){
        ui.removeCallbacks(update);cancelled=true;
        OnlineClient p=client;if(!handed&&p!=null)new Thread(p::close,"online-close").start();
        super.onDestroy();
    }
}
