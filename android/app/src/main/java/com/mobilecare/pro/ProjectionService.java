package com.mobilecare.pro;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;

public final class ProjectionService extends Service {
    static volatile boolean active=false;
    static volatile String status="لا توجد جلسة نشطة";
    private static final String CHANNEL="mobilecare-sharing";
    private HandlerThread worker;
    private Handler handler;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private volatile PinnedClient client;
    private OnlineClient online;
    private static volatile OnlineClient liveOnline;
    static OnlineClient currentOnline(){return active?liveOnline:null;}
    private volatile boolean stopped=true;
    private volatile boolean controlRequested=false, fullDisplayVerified=false, keepAccess=false, keyboardRequested=false;
    private volatile long deadline;
    private int width,height,screenWidth,screenHeight;
    private long lastInfo;
    private int failures;
    private byte[] lastFrame;
    private FolderAccess files;
    private long lastFrameSent;

    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i==null || "STOP".equals(i.getAction())){end("تم إيقاف المشاركة");return START_NOT_STICKY;}
        if(active)return START_NOT_STICKY;
        if(!i.getBooleanExtra("online",false)){stopSelf();return START_NOT_STICKY;}
        try {
            String invite=i.getStringExtra("invitation");
            int result=i.getIntExtra("result",Activity.RESULT_CANCELED);
            Intent data;
            if(Build.VERSION.SDK_INT>=33)data=i.getParcelableExtra("data",Intent.class);
            else data=i.getParcelableExtra("data");
            if(result!=Activity.RESULT_OK||data==null)throw new IllegalArgumentException("No consent");
            boolean viaInternet=i.getBooleanExtra("online",false);
            if(viaInternet){online=OnlineClient.take();if(online==null)throw new IllegalStateException("No approved session");}
            Invitation parsed=viaInternet?null:Invitation.parse(invite);
            controlRequested=!viaInternet&&i.getBooleanExtra("control",false)&&TouchService.available();
            keepAccess=controlRequested && i.getBooleanExtra("keepAccess",false);
            keyboardRequested=controlRequested && i.getBooleanExtra("keyboard",false);
            android.net.Uri tree=i.getParcelableExtra("folder");
            if(!viaInternet && tree!=null && android.provider.DocumentsContract.isTreeUri(tree))files=new FolderAccess(getContentResolver(),tree);
            fullDisplayVerified=Build.VERSION.SDK_INT<34;
            notification();
            stopped=false;active=true;liveOnline=online;status="جاري الاتصال بالكمبيوتر...";
            deadline=SystemClock.elapsedRealtime()+(viaInternet?15:30)*60*1000L;
            worker=new HandlerThread("MobileCare capture");worker.start();handler=new Handler(worker.getLooper());
            MediaProjectionManager m=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            projection=m.getMediaProjection(result,data);
            if(projection==null)throw new IllegalStateException("No projection");
            projection.registerCallback(new MediaProjection.Callback(){
                @Override public void onStop(){end("أوقف نظام Android المشاركة");}
                @Override public void onCapturedContentResize(int w,int h){
                    // If the captured region no longer matches the full display, revoke touch.
                    fullDisplayVerified=w==screenWidth && h==screenHeight;
                }
            },new Handler(Looper.getMainLooper()));
            DisplayMetrics metrics=new DisplayMetrics();
            ((WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(metrics);
            screenWidth=metrics.widthPixels;screenHeight=metrics.heightPixels;
            float scale=Math.min(1f,(viaInternet?640f:960f)/Math.max(screenWidth,screenHeight));
            width=Math.max(2,Math.round(screenWidth*scale));height=Math.max(2,Math.round(screenHeight*scale));
            reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);
            display=projection.createVirtualDisplay("MobileCare support",width,height,metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
            handler.post(()->{if(viaInternet)onlineTick();else connect(parsed);});
        } catch(Exception e){end("تعذر بدء المشاركة؛ أعد المحاولة بدعوة جديدة.");}
        return START_NOT_STICKY;
    }
    private void notification(){
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"مشاركة الشاشة",NotificationManager.IMPORTANCE_LOW));
        Intent stopIntent=new Intent(this,ProjectionService.class).setAction("STOP");
        PendingIntent stop=PendingIntent.getService(this,1,stopIntent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent open=PendingIntent.getActivity(this,2,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        Notification n=builder.setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(controlRequested?"MobileCare: مشاركة وتحكم باللمس":"MobileCare Pro: مشاركة الشاشة").setContentText("جلسة دعم فني مرئية. اضغط إيقاف لإنهائها.")
            .setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"إيقاف",stop).build()).build();
        if(Build.VERSION.SDK_INT>=29)startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(1,n);
    }
    private JSONObject info() throws Exception {
        JSONObject j=new JSONObject();
        BatteryManager bm=(BatteryManager)getSystemService(BATTERY_SERVICE);
        int battery=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        StatFs storage=new StatFs(Environment.getDataDirectory().getPath());
        j.put("manufacturer",Build.MANUFACTURER);j.put("model",Build.MODEL);j.put("android",Build.VERSION.RELEASE);j.put("sdk",Build.VERSION.SDK_INT);
        j.put("battery",battery>=0&&battery<=100?battery:-1);j.put("charging",bm.isCharging());
        j.put("storage_total",storage.getTotalBytes());j.put("storage_free",storage.getAvailableBytes());
        j.put("screen",screenWidth+" × "+screenHeight);
        return j;
    }
    private void connect(Invitation invitation){
        if(stopped)return;
        try {
            PinnedClient c=new PinnedClient(invitation);client=c;
            JSONObject payload=new JSONObject();payload.put("code",invitation.code);payload.put("info",info());
            c.token=c.json("/pair",payload,false).getString("token");
            if(stopped){closeRemote(c);return;}
            status=controlRequested?"المشاركة نشطة • تم السماح بالتحكم لهذه الجلسة":"المشاركة نشطة • عرض فقط";
            lastInfo=SystemClock.elapsedRealtime();handler.post(this::tick);
        }catch(Exception e){end("فشل الاقتران؛ تحقق من الدعوة والشبكة المحلية.");}
    }
    private void tick(){
        if(stopped)return;
        if(SystemClock.elapsedRealtime()>=deadline){end("انتهت مدة الجلسة");return;}
        try{
            long now=SystemClock.elapsedRealtime();
            if(now-lastInfo>4000){client.json("/info",info(),true);lastInfo=now;}
            byte[] frame=capture();
            if(frame!=null)lastFrame=frame;
            if(!stopped && (frame!=null || (controlRequested && canControl() && lastFrame!=null && now-lastFrameSent>1300))){
                byte[] outgoing=frame!=null?frame:lastFrame;
                client.post("/frame",outgoing,"image/jpeg",true);lastFrameSent=now;
            }
            if(controlRequested){
            boolean ready=canControl();
            JSONObject poll=new JSONObject().put("ready",ready).put("keyboard",ready&&keyboardRequested&&RemoteKeyboard.ready());
            JSONObject answer=client.json("/control/poll",poll,true);
            JSONObject command=answer.optJSONObject("command");
            if(command!=null && ready && canControl()){
                String kind=command.optString("kind");
                if(kind.equals("type")||kind.equals("erase")){if(keyboardRequested)RemoteKeyboard.deliver(command,()->keyboardRequested&&canControl());}
                else TouchService.deliver(command,this::canControl,screenWidth,screenHeight);
            }
            }
            if(files!=null){
                boolean fileReady=canManageFiles();
                JSONObject response=client.json("/files/poll",new JSONObject().put("ready",fileReady),true);
                JSONObject job=response.optJSONObject("job");
                if(job!=null&&fileReady&&canManageFiles()){
                    JSONObject result=files.execute(job,this::canManageFiles);
                    if(!stopped)client.json("/files/result",result,true);
                }
            }
            failures=0;
        }catch(PinnedClient.SessionEnded e){end("تم إنهاء الجلسة من الكمبيوتر");return;}
        catch(Exception e){if(++failures>=2){end("انقطع الاتصال؛ تم إيقاف المشاركة");return;}}
        if(!stopped)handler.postDelayed(this::tick,650);
    }
    private void onlineTick(){
        if(stopped)return;
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        KeyguardManager lock=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        if(SystemClock.elapsedRealtime()>=deadline||power==null||!power.isInteractive()||lock==null||lock.isKeyguardLocked()){end("توقفت جلسة الإنترنت");return;}
        try{
            if(online==null||!online.paired()){end("انتهت الموافقة على الجلسة");return;}
            if(stopped)return;
            byte[] frame=capture();if(!stopped&&frame!=null)online.send(frame);
            if(stopped)return;
            status="المشاركة نشطة • عبر الإنترنت • عرض ومشاركة ملفات باختيارك";
        }catch(Exception e){end("انقطع اتصال الإنترنت؛ توقفت المشاركة");return;}
        if(!stopped)handler.postDelayed(this::onlineTick,1200);
    }
    private boolean canManageFiles(){
        if(stopped||files==null||SystemClock.elapsedRealtime()>=deadline)return false;
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        KeyguardManager lock=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        return power!=null&&power.isInteractive()&&lock!=null&&!lock.isKeyguardLocked();
    }
    private boolean canControl(){
        if(stopped||!controlRequested||!fullDisplayVerified||!TouchService.controlWindowAllowed()||SystemClock.elapsedRealtime()>=deadline)return false;
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        KeyguardManager lock=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        if(power==null || !power.isInteractive() || lock==null || lock.isKeyguardLocked())return false;
        DisplayMetrics current=new DisplayMetrics();
        ((WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(current);
        return current.widthPixels==screenWidth && current.heightPixels==screenHeight;
    }
    private byte[] capture(){
        ImageReader r=reader;if(r==null)return null;
        try(Image image=r.acquireLatestImage()){
            if(image==null)return null;
            Image.Plane p=image.getPlanes()[0];
            if(p.getPixelStride()!=4)return null;
            java.nio.ByteBuffer source=p.getBuffer();
            java.nio.ByteBuffer pixels=java.nio.ByteBuffer.allocate(width*height*4);
            byte[] row=new byte[width*4];int base=source.position();
            for(int y=0;y<height;y++){
                int offset=base+y*p.getRowStride();
                if(offset+row.length>source.limit())return null;
                source.position(offset);source.get(row);pixels.put(row);
            }
            pixels.flip();
            Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            try{
                bitmap.copyPixelsFromBuffer(pixels);
                ByteArrayOutputStream out=new ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.JPEG,online!=null?45:65,out);
                return out.size()<=(online!=null?200_000:2_000_000)?out.toByteArray():null;
            }finally{bitmap.recycle();}
        }
    }
    private void closeRemote(PinnedClient c){try{if(c!=null&&!c.token.isEmpty())c.json("/stop",new JSONObject(),true);}catch(Exception ignored){}}
    private void end(String message){stopped=true;liveOnline=null;status=message;stopSelf();}
    @Override public void onDestroy(){
        stopped=true;active=false;liveOnline=null;
        if(controlRequested&&!keepAccess)TouchService.disableAfterSession();
        controlRequested=false;keyboardRequested=false;keepAccess=false;fullDisplayVerified=false;lastFrame=null;files=null;
        if(status.startsWith("المشاركة نشطة")||status.startsWith("جاري"))status="تم إيقاف المشاركة";
        if(handler!=null)handler.removeCallbacksAndMessages(null);
        // Release the capture resources on the same worker to avoid racing an acquired Image.
        MediaProjection mp=projection;VirtualDisplay vd=display;ImageReader ir=reader;PinnedClient c=client;OnlineClient oc=online;
        projection=null;display=null;reader=null;
        Runnable clean=()->{
            if(vd!=null)vd.release();if(ir!=null)ir.close();if(mp!=null)mp.stop();
            closeRemote(c);if(oc!=null)oc.close();
        };
        if(handler!=null){handler.post(clean);worker.quitSafely();}else clean.run();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
