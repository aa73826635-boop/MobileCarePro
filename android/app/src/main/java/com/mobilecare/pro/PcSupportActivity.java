package com.mobilecare.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONObject;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A separate, foreground-only reverse support session. No phone special permissions,
 * general shell, PC input injection, background access or screen/keystroke retrieval. */
public final class PcSupportActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService network=Executors.newSingleThreadExecutor();
    private volatile PinnedClient client;
    private volatile boolean visible=false, closed=false;
    private boolean finding=false, polling=false, permitted=false;
    private int generation=0;
    private EditText code;
    private TextView state,metrics,result;
    private Button connect,stop;
    private final Button[] tools=new Button[7];
    private static final String[] IDS={"system","storage","network","updates","taskmanager","display","sound"};
    private static final String[] TITLES={"معلومات النظام","إدارة التخزين","الشبكة والإنترنت","تحديثات Windows","مدير المهام","إعدادات العرض","إعدادات الصوت"};
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(7),0,dp(7));return t;}
    private Button button(LinearLayout p,String value){Button b=new Button(this);b.setText(value);p.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        Design d=new Design(this);LinearLayout p=d.col();ScrollView scroll=d.root(p);
        Button back=d.button(p,"العودة إلى مركز الدعم",false);back.setOnClickListener(v->finish());
        LinearLayout hero=d.card(p);hero.setBackground(d.hero());d.heading(hero,"صيانة Windows","اقتران آمن مع الكمبيوتر دون أذونات خاصة للهاتف.");
        state=d.label("لا توجد جلسة",15,Design.TEAL,true);d.add(hero,state,12);
        LinearLayout pairing=d.card(p);d.heading(pairing,"ربط الكمبيوتر","أنشئ رمز صيانة Windows في الكمبيوتر، أدخل الرمز هنا، ثم وافق على طلب الاتصال من الكمبيوتر.");
        code=d.field("0000000",true);code.setInputType(InputType.TYPE_CLASS_NUMBER);code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});code.setSaveEnabled(false);d.add(pairing,code,10);
        connect=d.button(pairing,"بحث تلقائي والاقتران",true);
        Button direct=d.button(pairing,"اتصال مباشر بعنوان الكمبيوتر",false);
        direct.setOnClickListener(v->{try{manual(Invitation.normalizeCode(code.getText().toString()));}catch(Exception e){code.setError("رمز من 7 أرقام");code.requestFocus();}});
        stop=d.button(pairing,"إنهاء اتصال الكمبيوتر",false);stop.setEnabled(false);
        LinearLayout monitor=d.card(p);d.heading(monitor,"مراقبة النظام","المعالج • الذاكرة • التخزين • مدة التشغيل");
        metrics=d.label("مؤشرات الكمبيوتر ستظهر بعد موافقته.",17,Design.INK,false);d.add(monitor,metrics,12);
        LinearLayout toolCard=d.card(p);d.heading(toolCard,"أدوات الصيانة","كل طلب يحتاج موافقة منفصلة على الكمبيوتر ثم تُفتح الأداة الرسمية.");
        for(int i=0;i<tools.length;i++){final String id=IDS[i];tools[i]=d.button(toolCard,TITLES[i],false);tools[i].setEnabled(false);tools[i].setOnClickListener(v->request(id));}
        result=d.label("",15,Design.TEAL,true);d.add(toolCard,result,10);
        d.add(p,d.label("لا يتم عرض شاشة Windows أو التحكم بالماوس ولوحة المفاتيح في هذا الإصدار. تنتهي الجلسة عند مغادرة الصفحة أو بعد 15 دقيقة ويمكن إنهاؤها من الكمبيوتر.",14,Design.MUTED,false),14);
        connect.setOnClickListener(v->{try{String c=Invitation.normalizeCode(code.getText().toString());discover(c,null);}catch(Exception e){code.setError("رمز من 7 أرقام");code.requestFocus();}});
        stop.setOnClickListener(v->disconnect("تم إنهاء الاتصال"));
        setContentView(scroll);p.setFocusableInTouchMode(true);p.requestFocus();
    }
    @Override protected void onStart(){super.onStart();visible=true;}
    @Override protected void onStop(){visible=false;disconnect("توقفت الجلسة عند مغادرة الشاشة");super.onStop();}
    @Override protected void onDestroy(){closed=true;network.shutdown();super.onDestroy();}
    private void refreshControls(boolean on,boolean busy){permitted=on;for(Button b:tools)b.setEnabled(on&&!busy);}
    private void discover(String c,String host){
        if(!visible||finding||client!=null)return;finding=true;connect.setEnabled(false);state.setText("جارٍ البحث عن الكمبيوتر...");
        final int g=++generation;
        network.execute(()->{
            List<Invitation> found;
            try{found=Discovery.find(c,host);}catch(Exception e){found=Collections.emptyList();}
            final List<Invitation> candidates=found;
            ui.post(()->{if(!visible||g!=generation)return;finding=false;connect.setEnabled(true);
                if(candidates.isEmpty())new AlertDialog.Builder(this).setTitle("لم يتم العثور على الكمبيوتر").setMessage("تأكد من إنشاء رمز صيانة Windows في برنامج الكمبيوتر 0.9 والاتصال بالشبكة المحلية نفسها.")
                    .setNegativeButton("إلغاء",null).setPositiveButton("بحث بعنوان الكمبيوتر",(d,w)->manual(c)).show();
                else if(candidates.size()==1)confirm(candidates.get(0));
                else{String[] names=new String[candidates.size()];for(int i=0;i<names.length;i++)names[i]=candidates.get(i).address+" · "+candidates.get(i).verification();
                    new AlertDialog.Builder(this).setTitle("اختر الكمبيوتر الموثوق").setItems(names,(d,n)->confirm(candidates.get(n))).setNegativeButton("إلغاء",null).show();}
            });
        });
    }
    private void manual(String c){
        if(!visible||finding||client!=null)return;
        DirectDialog.show(this,(host,label)->{
            if(!visible||finding||client!=null)return;finding=true;connect.setEnabled(false);state.setText("جارٍ التحقق من الاتصال المباشر...");
            final int g=++generation;
            network.execute(()->{Invitation found=null;String failure="";
                try{found=DirectConnection.find(c,host,label);}catch(javax.net.ssl.SSLHandshakeException|java.security.cert.CertificateException e){failure="بصمة الكمبيوتر أو عنوانه غير مطابق.";}catch(Exception e){failure="تعذر الوصول إلى عنوان LAN والمنفذ. تحقق من الشبكة والبرنامج.";}
                final Invitation i=found;final String message=failure;
                ui.post(()->{if(!visible||g!=generation)return;finding=false;connect.setEnabled(true);
                    if(i!=null)confirm(i);else{state.setText(message);new AlertDialog.Builder(this).setTitle("تعذر الاتصال المباشر").setMessage(message).setNegativeButton("إغلاق",null).setPositiveButton("تعديل العنوان",(x,y)->manual(c)).show();}
                });
            });
        });
    }
    private void confirm(Invitation i){
        new AlertDialog.Builder(this).setTitle("تحقق من هوية الكمبيوتر")
            .setMessage("العنوان: "+i.address+"\nالبصمة: "+i.verification()+"\nقارن البصمة بالكمبيوتر. هذا اتصال خاص بالصيانة، ولن تُعرض بيانات الهاتف أو تُطلب إمكانية الوصول.")
            .setNegativeButton("إلغاء",null).setPositiveButton("البصمة مطابقة، إرسال الطلب",(d,w)->pair(i)).show();
    }
    private void pair(Invitation i){if(!visible||finding||client!=null)return;finding=true;connect.setEnabled(false);state.setText("جارٍ إرسال طلب الصيانة...");
        final int g=++generation;network.execute(()->{
            PinnedClient c=null;
            try{c=new PinnedClient(i);c.token=c.json("/pc/pair",new JSONObject().put("code",i.code),false).getString("token");final PinnedClient connection=c;
                ui.post(()->{if(!visible||g!=generation){try{network.execute(()->stopRemote(connection));}catch(Exception ignored){}return;}finding=false;client=connection;code.setText("");code.setEnabled(false);stop.setEnabled(true);state.setText("بانتظار موافقة صاحب الكمبيوتر");poll();});
            }catch(Exception e){if(c!=null)stopRemote(c);ui.post(()->{if(g==generation&&visible){finding=false;connect.setEnabled(true);state.setText("تعذر الاقتران. تحقق من رمز صيانة الكمبيوتر والمهلة.");}});}
        });
    }
    private void poll(){final PinnedClient c=client;if(c==null||polling||!visible)return;polling=true;final int g=generation;
        network.execute(()->{try{JSONObject s=c.json("/pc/status",new JSONObject(),true);
            ui.post(()->{if(g!=generation||c!=client||!visible)return;polling=false;boolean approved=s.optBoolean("approved");state.setText(approved?"جلسة صيانة نشطة — "+s.optInt("seconds")+" ثانية متبقية":"بانتظار موافقة صاحب الكمبيوتر");refreshControls(approved,!s.optString("action").isEmpty());result.setText(s.optString("result"));JSONObject m=s.optJSONObject("metrics");if(m!=null)showMetrics(m);ui.postDelayed(this::poll,1500);});
            }catch(Exception e){ui.post(()->{if(g==generation&&c==client)disconnect("انتهى الاتصال أو تعذر الوصول إلى الكمبيوتر");});}
        });
    }
    private void showMetrics(JSONObject m){
        String cpu=m.has("cpu_percent")?m.optInt("cpu_percent")+"%":"جارٍ القياس";
        metrics.setText("النظام: "+m.optString("platform","Windows")+" "+m.optString("architecture","")+"\nالمعالج: "+cpu+" · "+m.optInt("logical_cpu")+" نواة منطقية\nالذاكرة المتاحة: "+gib(m,"ram_free")+" / "+gib(m,"ram_total")+"\nقرص النظام المتاح: "+gib(m,"disk_free")+" / "+gib(m,"disk_total")+"\nمدة التشغيل: "+(m.optLong("uptime_seconds")/60)+" دقيقة");
    }
    private String gib(JSONObject m,String k){return m.has(k)?String.format(java.util.Locale.US,"%.1f GB",m.optDouble(k)/1073741824.0):"—";}
    private void request(String action){
        final PinnedClient c=client;if(c==null||!permitted||!visible)return;refreshControls(true,true);result.setText("جارٍ إرسال الطلب...");final int g=generation;
        network.execute(()->{try{c.json("/pc/request",new JSONObject().put("action",action),true);ui.post(()->{if(g==generation&&visible)result.setText("بانتظار موافقة صاحب الكمبيوتر");});}
        catch(Exception e){ui.post(()->{if(g==generation&&visible){result.setText("تعذر إرسال الطلب");refreshControls(permitted,false);}});}});
    }
    private void stopRemote(PinnedClient c){if(c==null||c.token.isEmpty())return;try{c.json("/pc/stop",new JSONObject(),true);}catch(Exception ignored){}}
    private void disconnect(String message){
        generation++;finding=false;polling=false;final PinnedClient c=client;client=null;
        refreshControls(false,false);stop.setEnabled(false);connect.setEnabled(true);code.setEnabled(true);state.setText(message);result.setText("");metrics.setText("مؤشرات الكمبيوتر ستظهر بعد موافقته.");
        if(c!=null&&!closed)try{network.execute(()->stopRemote(c));}catch(Exception ignored){}
    }
}
