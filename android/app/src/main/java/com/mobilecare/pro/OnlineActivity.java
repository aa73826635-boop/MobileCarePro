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
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import java.io.*;

public class OnlineActivity extends Activity {
    private static final int NOTIFY=201, CAPTURE=202, PICK_FILE=203, SAVE_FILE=204;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private volatile OnlineClient client;
    private volatile boolean cancelled,handed;
    private EditText code;
    private TextView status,label;
    private Button join,approve,stop,sendFile,receiveFile,workshop;
    private TextView shareStatus;
    private volatile boolean fileBusy;
    private OnlineClient selectedSession,pendingSession;
    private OnlineClient.FileOffer pendingFile;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        Design d=new Design(this);LinearLayout body=d.col();setContentView(d.root(body));
        LinearLayout hero=d.card(body);hero.setBackground(d.hero());
        ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);logo.setContentDescription("الشرماني تك");LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(d.d(64),d.d(64));lp.gravity=android.view.Gravity.CENTER;hero.addView(logo,lp);
        d.heading(hero,"MobileCare Pro • 0.17","الشرماني تك | دعم عن بُعد عبر الإنترنت");
        status=d.label("أنشئ دعوة من برنامج الكمبيوتر.",15,Design.TEAL,true);d.add(hero,status,12);
        LinearLayout card=d.card(body);d.heading(card,"رمز الدعوة","أدخل رمز الدعوة المكوّن من 7 أرقام. يعمل على شبكات مختلفة عبر الإنترنت فقط.");
        code=d.field("0000000",true);code.setInputType(InputType.TYPE_CLASS_NUMBER);code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});d.add(card,code,12);
        join=d.button(card,"اتصال عبر الإنترنت",true);
        label=d.label("",20,Design.TEAL,true);label.setTextDirection(View.TEXT_DIRECTION_LTR);d.add(card,label,12);label.setVisibility(View.GONE);
        approve=d.button(card,"رمز التحقق مطابق، أوافق على العرض",true);approve.setVisibility(View.GONE);
        LinearLayout info=d.card(body);d.heading(info,"الأذونات والخصوصية","هذه الجلسة تعرض الشاشة وتتيح مشاركة ملفات مختارة يدويًا. لا يستطيع الكمبيوتر تصفح ملفاتك أو التحكم بالنظام. قارن رمز التحقق مع شخص تعرفه عبر قناة منفصلة. لا تُرسل الشاشة قبل موافقتك وموافقة الكمبيوتر وإذن نظام Android.");
        stop=d.button(info,"إلغاء / إيقاف المشاركة",false);stop.setTextColor(Design.RED);
        join.setOnClickListener(v->begin());approve.setOnClickListener(v->verify());stop.setOnClickListener(v->cancel());
        LinearLayout share=d.card(body);d.heading(share,"مشاركة الملفات الآمنة","اختر ملفًا بنفسك (حتى 512 كيلوبايت)، أو افحص ملفًا واردًا. لا يُحفظ شيء دون اختيارك.");
        shareStatus=d.label("تتاح المشاركة بعد قبول الجلسة من الطرفين.",14,Design.MUTED,false);d.add(share,shareStatus,8);
        sendFile=d.button(share,"اختيار ملف وإرساله",true);receiveFile=d.button(share,"فحص الملفات الواردة / دليل اللمس",false);
        sendFile.setEnabled(false);receiveFile.setEnabled(false);
        sendFile.setOnClickListener(v->pickFile());receiveFile.setOnClickListener(v->peekFile());
        LinearLayout interactive=d.card(body);d.heading(interactive,"مساحة الصيانة التفاعلية","يسمح لك هذا الوضع بالموافقة على تغيير تبويبات وقائمة وملاحظات التطبيق فقط.");
        workshop=d.button(interactive,"فتح مساحة الصيانة",true);workshop.setEnabled(false);workshop.setOnClickListener(v->startActivity(new Intent(this,WorkshopActivity.class)));
        LinearLayout extras=d.card(body);d.heading(extras,"مختبر الجهاز والمظهر","الفحوصات المحلية لا تتطلب جلسة دعم.");
        d.button(extras,"تشخيص الجهاز والاتصال",false).setOnClickListener(v->startActivity(new Intent(this,DiagnosticsActivity.class)));
        d.button(extras,"اختيار لون التطبيق",false).setOnClickListener(v->{
            if(join.isEnabled()&&!ProjectionService.active)new AlertDialog.Builder(this).setTitle("ألوان التطبيق").setSingleChoiceItems(Design.NAMES,d.palette,(dialog,n)->{d.savePalette(n);dialog.dismiss();recreate();}).setNegativeButton("إلغاء",null).show();
            else Toast.makeText(this,"أنه الجلسة أولاً",Toast.LENGTH_SHORT).show();
        });
        LinearLayout support=d.card(body);d.heading(support,"الشرماني تك","الدعم: +966547435058 • سناب وتيك توك: br_7720");
        d.button(support,"سياسة الخصوصية",false).setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/aa73826635-boop/MobileCarePro/blob/mobilecare-v017-shared-workshop/PRIVACY.md")));}catch(Exception e){Toast.makeText(this,"تعذر فتح الرابط",Toast.LENGTH_SHORT).show();}});
        if(ProjectionService.active){join.setEnabled(false);code.setEnabled(false);status.setText(ProjectionService.status);}
        ui.post(update);
    }
    private final Runnable update=new Runnable(){public void run(){
        if(handed||ProjectionService.active){status.setText(ProjectionService.status);if(!ProjectionService.active)stop.setText("إنهاء والعودة");}else if(!cancelled&&client==null&&!join.isEnabled()&&!code.isEnabled()){/* connection may be pending */}
        OnlineClient current=ProjectionService.currentOnline();boolean ready=current!=null&&current.sharing&&!fileBusy;
        sendFile.setEnabled(ready);receiveFile.setEnabled(ready);workshop.setEnabled(current!=null&&current.workshopSupported);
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
        if(r==PICK_FILE){OnlineClient c=selectedSession;selectedSession=null;if(result==RESULT_OK&&data!=null&&data.getData()!=null&&validSession(c))confirmSend(c,data.getData());else fileBusy=false;return;}
        if(r==SAVE_FILE){OnlineClient c=pendingSession;OnlineClient.FileOffer offer=pendingFile;pendingSession=null;pendingFile=null;if(result==RESULT_OK&&data!=null&&data.getData()!=null&&validSession(c)&&offer!=null)saveFile(c,offer,data.getData());else fileBusy=false;return;}
        if(r!=CAPTURE)return;
        OnlineClient p=client;
        if(result!=RESULT_OK||data==null||p==null||cancelled||ProjectionService.active||!OnlineClient.offer(p)){cancel();return;}
        Intent i=new Intent(this,ProjectionService.class);i.putExtra("online",true);i.putExtra("result",result);i.putExtra("data",data);
        try{if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);handed=true;status.setText("جارٍ بدء المشاركة...");}
        catch(Exception e){OnlineClient.discard(p);cancel();}
    }
    private boolean validSession(OnlineClient c){
        KeyguardManager lock=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        return c!=null&&c==ProjectionService.currentOnline()&&c.sharing&&lock!=null&&!lock.isKeyguardLocked();
    }
    private void fileNote(String message){ui.post(()->{if(!isFinishing()){shareStatus.setText(message);fileBusy=false;}});}
    private void pickFile(){
        OnlineClient c=ProjectionService.currentOnline();if(fileBusy||!validSession(c))return;
        selectedSession=c;fileBusy=true;
        try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK_FILE);}
        catch(Exception e){selectedSession=null;fileNote("تعذر فتح منتقي الملفات.");}
    }
    private String fileName(Uri uri){
        try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()){String name=cursor.getString(0);if(name!=null&&!name.isEmpty())return name;}
        }catch(Exception ignored){}
        return "MobileCare-file";
    }
    private void confirmSend(OnlineClient c,Uri uri){
        String name=fileName(uri);
        new AlertDialog.Builder(this).setTitle("تأكيد إرسال الملف").setMessage(name+"\nسيصل إلى الكمبيوتر بعد اختيارك. الحد الأقصى 512 كيلوبايت.")
          .setNegativeButton("إلغاء",(x,y)->fileBusy=false).setOnCancelListener(x->fileBusy=false)
          .setPositiveButton("إرسال",(x,y)->{
            shareStatus.setText("جارٍ قراءة الملف المختار وتشفيره...");
            new Thread(()->{try{
                if(!validSession(c))throw new IOException("Session ended");
                byte[] bytes;
                try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    if(in==null)throw new IOException();byte[] buf=new byte[8192];int n;
                    while((n=in.read(buf))!=-1){if(!validSession(c)||out.size()+n>OnlineClient.MAX_SHARE)throw new IOException();out.write(buf,0,n);}bytes=out.toByteArray();
                }
                if(!validSession(c))throw new IOException();c.offerFile(name,bytes);fileNote("تم عرض الملف للكمبيوتر؛ سيختار صاحبه الحفظ أو الرفض.");
            }catch(Exception e){fileNote("تعذر الإرسال: تحقق من حجم الملف أو الجلسة؛ قد يكون هناك ملف معلق.");}},"share-send").start();
          }).show();
    }
    private void peekFile(){
        OnlineClient c=ProjectionService.currentOnline();if(fileBusy||!validSession(c))return;
        fileBusy=true;shareStatus.setText("جارٍ فحص الملف الوارد...");
        new Thread(()->{try{OnlineClient.FileOffer offer=c.peekFile();ui.post(()->{
            if(!validSession(c)){fileNote("انتهت الجلسة.");return;}
            if(offer==null){fileNote("لا يوجد ملف وارد حاليًا.");return;}
            String message=offer.name+"\n"+offer.bytes.length+" بايت. هل تريد حفظه؟";
            if(offer.name.equals("MobileCare-touch-guide.txt")&&offer.bytes.length<=200){message+="\n\nتوجيه اختياري: "+new String(offer.bytes,java.nio.charset.StandardCharsets.UTF_8)+"\nنفّذ اللمس بنفسك إذا كنت موافقًا.";}
            new AlertDialog.Builder(this).setTitle("ملف وارد من الكمبيوتر").setMessage(message)
              .setNeutralButton("لاحقًا",(x,y)->fileBusy=false).setOnCancelListener(x->fileBusy=false)
              .setNegativeButton("رفض",(x,y)->new Thread(()->{try{if(validSession(c))c.discardFile(offer.seq);fileNote("تم رفض الملف.");}catch(Exception e){fileNote("تعذر الرفض؛ قد يكون العرض انتهى.");}},"share-decline").start())
              .setPositiveButton("حفظ",(x,y)->{
                pendingSession=c;pendingFile=offer;
                try{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/octet-stream");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,offer.name);startActivityForResult(i,SAVE_FILE);}
                catch(Exception e){pendingSession=null;pendingFile=null;fileNote("تعذر فتح نافذة حفظ الملف.");}
              }).show();
        });}catch(Exception e){fileNote("تعذر فحص الملف؛ تحقق من الجلسة.");}},"share-peek").start();
    }
    private void saveFile(OnlineClient c,OnlineClient.FileOffer offer,Uri uri){
        shareStatus.setText("جارٍ حفظ الملف في المكان الذي اخترته...");
        new Thread(()->{try{
            if(!validSession(c))throw new IOException();
            try(OutputStream out=getContentResolver().openOutputStream(uri,"w")){if(out==null)throw new IOException();out.write(offer.bytes);}
            try{c.discardFile(offer.seq);}catch(Exception ignored){}fileNote("تم حفظ الملف المختار.");
        }catch(Exception e){fileNote("تعذر حفظ الملف.");}},"share-save").start();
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
