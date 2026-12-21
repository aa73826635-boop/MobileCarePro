package com.mobilecare.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.*;
import android.graphics.*;
import android.hardware.*;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.*;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** User-initiated, local diagnostics. No personal identifiers or background collection. */
public final class DiagnosticsActivity extends Activity implements SensorEventListener {
    private TextView report,sensors,connection;
    private SensorManager sm;
    private ToneGenerator tone;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private String acc="—",prox="—",light="—";
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        Design d=new Design(this);LinearLayout root=d.col();setContentView(d.root(root));
        LinearLayout hero=d.card(root);d.heading(hero,"مختبر الجهاز","MobileCare Pro Ultimate • فحوصات محلية دون إرسال معلومات إلى الإنترنت");
        report=d.label("",14,Design.INK,false);d.add(hero,report,12);
        Button refresh=d.button(hero,"تحديث تقرير الجهاز",true);refresh.setOnClickListener(v->refresh());
        Button share=d.button(hero,"مشاركة التقرير",false);share.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("مشاركة تقرير التشخيص").setMessage("ستختار التطبيق الذي يستلم معلومات الجهاز والبطارية والتخزين. لا يحتوي التقرير على IMEI أو رقم هاتف أو بيانات شخصية.").setNegativeButton("إلغاء",null).setPositiveButton("مشاركة",(a,c)->{
            Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"الشرماني تك — تقرير الجهاز\n"+report.getText());startActivity(Intent.createChooser(i,"مشاركة تقرير الجهاز"));
        }).show());
        LinearLayout screen=d.card(root);d.heading(screen,"اختبارات الشاشة واللمس","اختبارات مرئية يقيّم نتيجتها صاحب الهاتف. لا تعني سلامة كل أجزاء الشاشة.");
        d.button(screen,"فحص ألوان الشاشة",true).setOnClickListener(v->colorTest());
        d.button(screen,"اختبار مناطق اللمس",false).setOnClickListener(v->touchTest());
        LinearLayout hardware=d.card(root);d.heading(hardware,"الصوت والكاميرا والاهتزاز","اضغط على الاختبار المطلوب ثم تحقق من الجهاز بنفسك.");
        d.button(hardware,"تشغيل نغمة اختبار قصيرة",false).setOnClickListener(v->playTone());
        d.button(hardware,"فتح الكاميرا للاختبار",false).setOnClickListener(v->{try{startActivity(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));}catch(Exception e){Toast.makeText(this,"تطبيق الكاميرا غير متاح",Toast.LENGTH_SHORT).show();}});
        d.button(hardware,"اختبار الاهتزاز",false).setOnClickListener(v->{try{Vibrator x=(Vibrator)getSystemService(VIBRATOR_SERVICE);if(x==null||!x.hasVibrator()){Toast.makeText(this,"الاهتزاز غير متاح",Toast.LENGTH_SHORT).show();return;}if(Build.VERSION.SDK_INT>=26)x.vibrate(VibrationEffect.createOneShot(350,VibrationEffect.DEFAULT_AMPLITUDE));else x.vibrate(350);}catch(Exception e){Toast.makeText(this,"تعذر اختبار الاهتزاز",Toast.LENGTH_SHORT).show();}});
        LinearLayout sensor=d.card(root);d.heading(sensor,"الحساسات","تتحرك القيم فقط أثناء عرض هذه الصفحة إذا كان الجهاز يدعم الحساس.");
        sensors=d.label("",14,Design.INK,false);d.add(sensor,sensors,8);sm=(SensorManager)getSystemService(SENSOR_SERVICE);
        LinearLayout net=d.card(root);d.heading(net,"فحص الاتصال عبر الإنترنت","يتحقق من الوصول إلى خدمة الربط الرسمية عند طلبك. لا يُرسل رمز الدعوة أو ملفاتك.");
        connection=d.label("لم يبدأ الفحص",14,Design.INK,false);d.add(net,connection,8);
        Button check=d.button(net,"اختبار خادم رمز الدعوة",true);check.setOnClickListener(v->checkRelay(check));
        LinearLayout sys=d.card(root);d.heading(sys,"إعدادات Android","الأزرار تفتح الإعدادات الرسمية؛ لا تغيّرها تلقائيًا.");
        d.button(sys,"إعدادات البطارية",false).setOnClickListener(v->setting(Settings.ACTION_BATTERY_SAVER_SETTINGS));
        d.button(sys,"إدارة التخزين",false).setOnClickListener(v->setting(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        d.button(sys,"إعدادات الشبكة",false).setOnClickListener(v->setting(Settings.ACTION_WIRELESS_SETTINGS));
        d.button(sys,"إدارة التطبيقات",false).setOnClickListener(v->setting(Settings.ACTION_APPLICATION_SETTINGS));
        d.button(root,"العودة",false).setOnClickListener(v->finish());
        refresh();
    }
    private void checkRelay(Button button){
        button.setEnabled(false);connection.setText("جارٍ الاتصال بالخادم؛ قد يتأخر الخادم المجاني عند بدء التشغيل...");
        new Thread(()->{
            String result;long start=SystemClock.elapsedRealtime();javax.net.ssl.HttpsURLConnection c=null;
            try{
                c=(javax.net.ssl.HttpsURLConnection)new java.net.URL("https://mobilecare-pairing-beta.onrender.com/health").openConnection();
                c.setConnectTimeout(20000);c.setReadTimeout(35000);c.setInstanceFollowRedirects(false);c.setRequestMethod("GET");
                int code=c.getResponseCode();
                result=code==200?"الخادم متاح عبر HTTPS ("+(SystemClock.elapsedRealtime()-start)+" ms). أنشئ دعوة جديدة من الكمبيوتر.":"استجابة الخادم HTTP "+code+"؛ حاول لاحقًا.";
            }catch(Exception e){result="تعذر الوصول للخادم. تحقق من الإنترنت وانتظر قليلًا ثم جرّب مجددًا.";}
            finally{if(c!=null)c.disconnect();}
            final String message=result;
            ui.post(()->{if(!isFinishing()&&!isDestroyed()){connection.setText(message);button.setEnabled(true);}});
        },"mobilecare-health").start();
    }
    private void setting(String a){try{startActivity(new Intent(a));}catch(Exception e){Toast.makeText(this,"الإعداد غير متاح",Toast.LENGTH_SHORT).show();}}
    private String gib(long n){return String.format(Locale.US,"%.2f GiB",n/1073741824.0);}
    private void refresh(){
        StringBuilder s=new StringBuilder();
        s.append("الشركة: ").append(Build.MANUFACTURER).append("\nالموديل: ").append(Build.MODEL).append("\nAndroid: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\nالبناء: ").append(Build.DISPLAY);
        if(Build.VERSION.SDK_INT>=31)s.append("\nالمعالج المبلغ عنه: ").append(Build.SOC_MANUFACTURER).append(" ").append(Build.SOC_MODEL);
        s.append("\nبنية المعالج: ").append(android.text.TextUtils.join(", ",Build.SUPPORTED_ABIS)).append("\nعدد الأنوية المتاحة: ").append(Runtime.getRuntime().availableProcessors());
        StatFs fs=new StatFs(Environment.getDataDirectory().getPath());s.append("\nالتخزين الداخلي: ").append(gib(fs.getAvailableBytes())).append(" متاح / ").append(gib(fs.getTotalBytes()));
        android.app.ActivityManager.MemoryInfo m=new android.app.ActivityManager.MemoryInfo();((android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);s.append("\nالذاكرة RAM: ").append(gib(m.totalMem)).append(" — المتاح ").append(gib(m.availMem));
        Intent battery=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(battery!=null){
            int level=battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=battery.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
            if(level>=0&&scale>0)s.append("\nالبطارية: ").append(Math.round(100f*level/scale)).append("%");
            int temp=battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
            if(temp!=Integer.MIN_VALUE)s.append("\nدرجة حرارة البطارية المبلغ عنها: ").append(String.format(Locale.US,"%.1f °C",temp/10f));
            int volt=battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE,-1);if(volt>0)s.append("\nجهد البطارية: ").append(volt).append(" mV");
            int status=battery.getIntExtra(BatteryManager.EXTRA_STATUS,-1);s.append("\nحالة الشحن: ").append(status==BatteryManager.BATTERY_STATUS_CHARGING?"تشحن":status==BatteryManager.BATTERY_STATUS_FULL?"ممتلئة":"غير معروفة / لا تشحن");
            int health=battery.getIntExtra(BatteryManager.EXTRA_HEALTH,-1);s.append("\nحالة النظام للبطارية: ").append(health==BatteryManager.BATTERY_HEALTH_GOOD?"جيدة":health==BatteryManager.BATTERY_HEALTH_OVERHEAT?"حرارة مرتفعة":health==BatteryManager.BATTERY_HEALTH_DEAD?"تالفة بحسب النظام":"غير متاحة / حالة أخرى");
        }
        android.util.DisplayMetrics metrics=new android.util.DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(metrics);s.append("\nالشاشة: ").append(metrics.widthPixels).append(" × ").append(metrics.heightPixels);
        try{ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);Network n=cm.getActiveNetwork();NetworkCapabilities cap=n==null?null:cm.getNetworkCapabilities(n);s.append("\nالشبكة: ").append(cap==null?"غير متصلة":cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"بيانات الهاتف":cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":"أخرى");
            if(cap!=null)s.append("\nاتصال الإنترنت بحسب النظام: ").append(cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?"متحقق":"غير متحقق");
        }catch(Exception ignored){}
        s.append("\n\nالنتيجة قراءة أولية وليست قياساً لصحة البطارية الفعلية.");
        report.setText(s.toString());showSensors();
    }
    private void playTone(){
        try{if(tone!=null){tone.release();tone=null;}tone=new ToneGenerator(AudioManager.STREAM_MUSIC,40);tone.startTone(ToneGenerator.TONE_DTMF_5,700);ui.postDelayed(()->{if(tone!=null){tone.release();tone=null;}},1000);}catch(Exception e){Toast.makeText(this,"تعذر تشغيل النغمة",Toast.LENGTH_SHORT).show();}
    }
    private void colorTest(){
        Dialog d=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        int[] colors={Color.RED,Color.GREEN,Color.BLUE,Color.WHITE,Color.BLACK};
        int[] pos={0};FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(colors[0]);
        TextView text=new TextView(this);text.setText("المس الشاشة للتبديل بين الألوان. زر الرجوع للخروج.");text.setTextSize(18);text.setTextColor(Color.WHITE);text.setBackgroundColor(0x88000000);text.setGravity(Gravity.CENTER);frame.addView(text,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));frame.setOnClickListener(v->{pos[0]++;if(pos[0]>=colors.length)d.dismiss();else frame.setBackgroundColor(colors[pos[0]]);});
        d.setContentView(frame);d.show();
    }
    private void touchTest(){
        Dialog d=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        View v=new View(this){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final boolean[] seen=new boolean[25];
            @Override protected void onDraw(Canvas c){float w=getWidth()/5f,h=(getHeight()-100)/5f;c.drawColor(0xff0a1828);int count=0;
                for(int i=0;i<25;i++){if(seen[i])count++;p.setColor(seen[i]?0xff35ddca:0xff18374a);int x=i%5,y=i/5;c.drawRect(x*w+3,y*h+3,(x+1)*w-3,(y+1)*h-3,p);}
                p.setColor(Color.WHITE);p.setTextSize(36);p.setTextAlign(Paint.Align.CENTER);c.drawText(count+" / 25",getWidth()/2f,getHeight()-48,p);}
            @Override public boolean onTouchEvent(android.view.MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_DOWN||e.getActionMasked()==MotionEvent.ACTION_MOVE||e.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN){for(int i=0;i<e.getPointerCount();i++){int x=(int)(e.getX(i)/(getWidth()/5f)),y=(int)(e.getY(i)/((getHeight()-100)/5f));if(x>=0&&x<5&&y>=0&&y<5)seen[y*5+x]=true;}invalidate();return true;}return true;}
        };
        d.setContentView(v);d.show();Toast.makeText(this,"المس جميع المناطق؛ زر الرجوع للخروج.",Toast.LENGTH_LONG).show();
    }
    private Sensor sensor(int t){return sm==null?null:sm.getDefaultSensor(t);}
    private void showSensors(){if(sensors==null)return;
        sensors.setText("التسارع: "+(sensor(Sensor.TYPE_ACCELEROMETER)==null?"غير متاح":acc)+"\nالقرب: "+(sensor(Sensor.TYPE_PROXIMITY)==null?"غير متاح":prox)+"\nالإضاءة: "+(sensor(Sensor.TYPE_LIGHT)==null?"غير متاح":light)+"\nالجيروسكوب: "+(sensor(Sensor.TYPE_GYROSCOPE)==null?"غير متاح":"متاح"));
    }
    @Override public void onSensorChanged(SensorEvent e){switch(e.sensor.getType()){
        case Sensor.TYPE_ACCELEROMETER:acc=String.format(Locale.US,"%.1f / %.1f / %.1f m/s²",e.values[0],e.values[1],e.values[2]);break;
        case Sensor.TYPE_PROXIMITY:prox=String.format(Locale.US,"%.1f cm",e.values[0]);break;
        case Sensor.TYPE_LIGHT:light=String.format(Locale.US,"%.1f lux",e.values[0]);break;
        default:return;
    }showSensors();}
    @Override public void onAccuracyChanged(Sensor s,int a){}
    @Override protected void onResume(){super.onResume();if(sm!=null)for(int t:new int[]{Sensor.TYPE_ACCELEROMETER,Sensor.TYPE_PROXIMITY,Sensor.TYPE_LIGHT}){Sensor s=sensor(t);if(s!=null)sm.registerListener(this,s,SensorManager.SENSOR_DELAY_UI);}}
    @Override protected void onPause(){if(sm!=null)sm.unregisterListener(this);if(tone!=null){tone.release();tone=null;}super.onPause();}
    @Override protected void onDestroy(){ui.removeCallbacksAndMessages(null);if(tone!=null)tone.release();super.onDestroy();}
}
