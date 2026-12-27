package com.mobilecare.pro;

import android.app.*;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.security.SecureRandom;
import java.util.Locale;

/** A local foreground shared document only. Never synthesizes Android input. */
public class WorkshopActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private volatile boolean visible;
    private volatile String epoch="";
    private volatile long generation;
    private volatile OnlineClient client;
    private TextView status,tabTitle,note;
    private Button enable,stop;
    private LinearLayout checklist,notes,help;
    private CheckBox[] checks=new CheckBox[3];
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        Design d=new Design(this);LinearLayout body=d.col();setContentView(d.root(body));
        LinearLayout card=d.card(body);card.setBackground(d.hero());
        d.heading(card,"مساحة الصيانة التفاعلية","مشاركة تبويبات وقائمة وملاحظات داخل MobileCare فقط.");
        status=d.label("غير نشطة — تحتاج موافقتك.",15,Design.TEAL,true);d.add(card,status,12);
        enable=d.button(card,"السماح بتغيير المساحة فقط",true);
        stop=d.button(card,"إيقاف التفاعل",false);stop.setEnabled(false);stop.setTextColor(Design.RED);
        LinearLayout content=d.card(body);tabTitle=d.label("قائمة الفحص",20,Design.TEAL,true);d.add(content,tabTitle,0);
        checklist=d.col();String[] titles={"فحص البطارية","فحص التخزين","فحص الشاشة"};
        for(int i=0;i<3;i++){checks[i]=d.check(titles[i]);checks[i].setClickable(false);checks[i].setFocusable(false);d.add(checklist,checks[i],6);}
        d.add(content,checklist,8);
        notes=d.col();note=d.label("لا توجد ملاحظات مشتركة",17,Design.INK,false);d.add(notes,note,8);d.add(content,notes,8);notes.setVisibility(View.GONE);
        help=d.col();d.add(help,d.label("يستطيع فني الدعم تحديد تبويب وكتابة ملاحظة وتغيير قائمة الفحص فقط. لا تستخدم المساحة لكلمات المرور. يمكنك إنهاؤها بالرجوع أو إيقاف التفاعل.",15,Design.MUTED,false),8);d.add(content,help,8);help.setVisibility(View.GONE);
        enable.setOnClickListener(v->{
            if(!usable(ProjectionService.currentOnline())){status.setText("تحتاج جلسة 0.17 أو أحدث نشطة على الهاتف والكمبيوتر.");return;}
            new AlertDialog.Builder(this).setTitle("تأكيد مشاركة المساحة").setMessage("أسمح للكمبيوتر بتغيير التبويب والملاحظات وقائمة الفحص هنا فقط، ما دمت على هذه الشاشة. لن يتحكم بأي تطبيق آخر أو إذن نظام.")
              .setNegativeButton("إلغاء",null).setPositiveButton("أوافق",(a,b)->begin()).show();
        });
        stop.setOnClickListener(v->disable("تم إيقاف التفاعل."));
        d.button(body,"العودة للجلسة",false).setOnClickListener(v->finish());
    }
    private boolean usable(OnlineClient c){
        KeyguardManager lock=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        return visible&&c!=null&&c==ProjectionService.currentOnline()&&c.workshopSupported&&lock!=null&&!lock.isKeyguardLocked();
    }
    private boolean active(OnlineClient c,String e,long g){return generation==g&&epoch.equals(e)&&usable(c);}
    private String randomEpoch(){
        byte[] b=new byte[16];new SecureRandom().nextBytes(b);StringBuilder s=new StringBuilder();
        for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();
    }
    private void begin(){
        OnlineClient c=ProjectionService.currentOnline();if(!usable(c)||!epoch.isEmpty())return;
        String e=randomEpoch();long g=++generation;epoch=e;client=c;enable.setEnabled(false);stop.setEnabled(true);status.setText("جارٍ تفعيل المساحة...");
        new Thread(()->{
            try{
                c.workEnable(e);
                if(!active(c,e,g))return;
                ui.post(()->{if(active(c,e,g))status.setText("مساحة نشطة • بإمكانك الإيقاف الآن");});
                long last=0;java.util.concurrent.atomic.AtomicLong ack=new java.util.concurrent.atomic.AtomicLong(0);
                while(active(c,e,g)){
                    OnlineClient.WorkState s=c.workPoll(e,last,ack.get());
                    if(s!=null){last=s.seq;ui.post(()->{if(active(c,e,g)){applyState(s);ack.set(s.seq);}});}
                    Thread.sleep(2000);
                }
            }catch(Exception ignored){}
            finally{
                // Local data must disappear even when remote cleanup is slow or fails.
                ui.post(()->{if(generation==g)disable("توقفت المساحة؛ يمكنك طلب الموافقة مجددًا.",false);});
                try{c.workStop(e);}catch(Exception ignored){}
            }
        },"foreground-workshop").start();
    }
    private void applyState(OnlineClient.WorkState s){
        checklist.setVisibility("checklist".equals(s.tab)?View.VISIBLE:View.GONE);
        notes.setVisibility("notes".equals(s.tab)?View.VISIBLE:View.GONE);
        help.setVisibility("help".equals(s.tab)?View.VISIBLE:View.GONE);
        tabTitle.setText("checklist".equals(s.tab)?"قائمة الفحص":"notes".equals(s.tab)?"الملاحظات":"التعليمات");
        for(int i=0;i<3;i++)checks[i].setChecked((s.checks&(1<<i))!=0);
        note.setText(s.note.isEmpty()?"لا توجد ملاحظات مشتركة":s.note);
        status.setText("مساحة نشطة • تم تحديثها من الكمبيوتر");
    }
    private void disable(String message){disable(message,true);}
    private void disable(String message,boolean notifyRelay){
        String e=epoch;OnlineClient c=client;generation++;epoch="";client=null;
        status.setText(message);enable.setEnabled(true);stop.setEnabled(false);
        // Erase ephemeral document locally as soon as consent stops.
        note.setText("لا توجد ملاحظات مشتركة");for(CheckBox b:checks)b.setChecked(false);
        checklist.setVisibility(View.VISIBLE);notes.setVisibility(View.GONE);help.setVisibility(View.GONE);tabTitle.setText("قائمة الفحص");
        if(notifyRelay&&c!=null&&!e.isEmpty())new Thread(()->{try{c.workStop(e);}catch(Exception ignored){}},"workshop-stop").start();
    }
    @Override protected void onResume(){super.onResume();visible=true;}
    @Override protected void onPause(){visible=false;disable("توقفت المشاركة التفاعلية عند مغادرة المساحة.");super.onPause();}
}
