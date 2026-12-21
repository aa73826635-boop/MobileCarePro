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
        ScrollView scroll=new ScrollView(this);LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(dp(22),dp(26),dp(22),dp(22));scroll.addView(p);
        TextView header=label("صيانة Windows",24,0xff42d7c4);header.setGravity(Gravity.CENTER);p.addView(header);
        p.addView(label("في برنامج الكمبيوتر، اضغط رمز صيانة Windows. أدخل الرمز هنا وطابق بصمة هوية الكمبيوتر، ثم وافق على طلب الاتصال من الكمبيوتر نفسه.",16,0xffb4c5d4));
        code=new EditText(this);code.setInputType(InputType.TYPE_CLASS_NUMBER);code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});code.setHint("0000000");code.setGravity(Gravity.CENTER);code.setTextSize(28);code.setSingleLine(true);code.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);code.setSaveEnabled(false);p.addView(code);
        connect=button(p,"البحث والاقتران");stop=button(p,"إنهاء اتصال الكمبيوتر");stop.setEnabled(false);
        state=label("لا توجد جلسة",16,0xff42d7c4);p.addView(state);
        metrics=label("مؤشرات الكمبيوتر ستظهر بعد موافقته.",18,Color.WHITE);p.addView(metrics);
        p.addView(label("أدوات صيانة الكمبيوتر — كل طلب يحتاج موافقة منفصلة على الكمبيوتر، ثم تُفتح الأداة الرسمية دون أوامر صامتة.",15,0xffb4c5d4));
        for(int i=0;i<tools.length;i++){final String id=IDS[i];tools[i]=button(p,TITLES[i]);tools[i].setEnabled(false);tools[i].setOnClickListener(v->request(id));}
        result=label("",16,0xff42d7c4);p.addView(result);
        p.addView(label("مزامنة مؤشرات النظام فقط عبر الشبكة المحلية. لا يتم عرض شاشة Windows أو التحكم بالماوس ولوحة المفاتيح في هذه المرحلة. تنتهي الجلسة عند مغادرة الصفحة أو بعد 15 دقيقة ويمكن إنهاؤها من الكمبيوتر.",14,0xffb4c5d4));
        connect.setOnClickListener(v->{try{String c=Invitation.normalizeCode(code.getText().toString());discover(c,null);}catch(Exception e){code.setError("رمز من 7 أرقام");}});
        stop.setOnClickListener(v->disconnect("تم إنهاء الاتصال"));
        setContentView(scroll);
        if(Build.VERSION.SDK_INT>=30){scroll.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets s=i.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());v.setPadding(s.left,s.top,s.right,s.bottom);return i;});scroll.requestApplyInsets();}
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
                if(candidates.isEmpty())new AlertDialog.Builder(this).setTitle("لم يتم العثور على الكمبيوتر").setMessage("تأكد من إنشاء رمز صيانة Windows في برنامج الكمبيوتر 0.8 والاتصال بالشبكة المحلية نفسها.")
                    .setNegativeButton("إلغاء",null).setPositiveButton("بحث بعنوان الكمبيوتر",(d,w)->manual(c)).show();
                else if(candidates.size()==1)confirm(candidates.get(0));
                else{String[] names=new String[candidates.size()];for(int i=0;i<names.length;i++)names[i]=candidates.get(i).address+" · "+candidates.get(i).verification();
                    new AlertDialog.Builder(this).setTitle("اختر الكمبيوتر الموثوق").setItems(names,(d,n)->confirm(candidates.get(n))).setNegativeButton("إلغاء",null).show();}
            });
        });
    }
    private void manual(String c){EditText ip=new EditText(this);ip.setHint("192.168.1.10");ip.setSingleLine(true);ip.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        new AlertDialog.Builder(this).setTitle("عنوان الكمبيوتر المحلي").setView(ip).setNegativeButton("إلغاء",null).setPositiveButton("بحث",(d,w)->{String h=ip.getText().toString().trim();if(Invitation.localAddress(h))discover(c,h);else state.setText("عنوان محلي غير صالح");}).show();}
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
