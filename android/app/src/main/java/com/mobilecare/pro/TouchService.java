package com.mobilecare.pro;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import org.json.JSONObject;

/** Explicitly enabled by the device owner. Receives no window-content access.
 * Only dispatches a single, bounded, operator-requested gesture while the
 * same foreground screen-sharing session still permits control.
 */
public final class TouchService extends AccessibilityService {
    interface Gate { boolean stillAllowed(); }
    private static volatile TouchService instance;
    private final Handler main=new Handler(Looper.getMainLooper());
    private boolean gestureBusy=false;
    private volatile String foregroundPackage="";

    @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        // Keep only the latest package name locally, never send it or inspect UI nodes.
        if(event!=null && event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            foregroundPackage=event.getPackageName()==null?"":event.getPackageName().toString();
    }
    static boolean controlWindowAllowed(){
        TouchService s=instance;
        if(s==null)return false;
        String p=s.foregroundPackage.toLowerCase(java.util.Locale.ROOT);
        return !p.isEmpty() && !p.equals("android") && !p.equals("com.android.systemui") &&
               !p.equals("com.android.settings") && !p.contains("permissioncontroller") &&
               !p.contains("packageinstaller") && !p.contains("settings");
    }
    @Override public void onInterrupt(){gestureBusy=false;}
    @Override public void onDestroy(){if(instance==this)instance=null;super.onDestroy();}
    static boolean available(){return instance!=null;}
    static void disableAfterSession(){
        TouchService s=instance;
        if(s!=null)s.main.post(()->{if(instance==s)s.disableSelf();});
    }
    static void deliver(JSONObject cmd, Gate gate,int width,int height){
        TouchService s=instance;
        if(s==null)return;
        s.main.post(()->{
            if(instance!=s || !controlWindowAllowed() || !gate.stillAllowed() || s.gestureBusy || width<2 || height<2)return;
            try{s.execute(cmd,gate,width,height);}catch(Exception ignored){s.gestureBusy=false;}
        });
    }
    private static float coord(JSONObject c,String key,int size)throws Exception{
        double n=c.getDouble(key);
        if(!Double.isFinite(n)||n<0||n>1)throw new IllegalArgumentException("Invalid point");
        return (float)(n*(size-1));
    }
    private void execute(JSONObject c,Gate gate,int w,int h)throws Exception{
        if(!gate.stillAllowed())return;
        String kind=c.getString("kind");
        if("back".equals(kind)){performGlobalAction(GLOBAL_ACTION_BACK);return;}
        if("home".equals(kind)){performGlobalAction(GLOBAL_ACTION_HOME);return;}
        if(!"tap".equals(kind)&&!"hold".equals(kind)&&!"swipe".equals(kind))return;
        float x=coord(c,"x",w),y=coord(c,"y",h);
        Path path=new Path();path.moveTo(x,y);
        int duration="hold".equals(kind)?600:75;
        if("swipe".equals(kind)){
            path.lineTo(coord(c,"x2",w),coord(c,"y2",h));duration=350;
        }
        if(!gate.stillAllowed())return;
        GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,duration)).build();
        gestureBusy=true;
        boolean ok=dispatchGesture(gesture,new GestureResultCallback(){
            @Override public void onCompleted(GestureDescription g){gestureBusy=false;}
            @Override public void onCancelled(GestureDescription g){gestureBusy=false;}
        },main);
        if(!ok)gestureBusy=false;
        else main.postDelayed(()->gestureBusy=false,1200);
    }
}
