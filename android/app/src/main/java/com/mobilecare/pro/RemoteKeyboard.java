package com.mobilecare.pro;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONObject;

public final class RemoteKeyboard extends InputMethodService {
    private static volatile RemoteKeyboard instance;
    private volatile boolean focused=false;
    private final Handler main=new Handler(Looper.getMainLooper());
    @Override public void onCreate(){super.onCreate();instance=this;}
    @Override public void onDestroy(){if(instance==this)instance=null;super.onDestroy();}
    @Override public void onStartInput(EditorInfo info,boolean restarting){super.onStartInput(info,restarting);focused=allowedField(info);}
    @Override public void onFinishInput(){focused=false;super.onFinishInput();}
    @Override public void onFinishInputView(boolean finishingInput){focused=false;super.onFinishInputView(finishingInput);}
    @Override public void onStartInputView(EditorInfo info,boolean restarting){super.onStartInputView(info,restarting);focused=allowedField(info);}
    @Override public View onCreateInputView(){
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(12,12,12,12);
        TextView text=new TextView(this);text.setText("MobileCare: لوحة إدخال عن بُعد. أوقف الجلسة أو غيّر لوحة المفاتيح في أي وقت.");layout.addView(text);
        Button switcher=new Button(this);switcher.setText("اختيار لوحة مفاتيح أخرى");layout.addView(switcher);
        switcher.setOnClickListener(v->((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        return layout;
    }
    private static boolean allowedField(EditorInfo e){
        if(e==null)return false;
        int cls=e.inputType&InputType.TYPE_MASK_CLASS, variation=e.inputType&InputType.TYPE_MASK_VARIATION;
        if(cls!=InputType.TYPE_CLASS_TEXT&&cls!=InputType.TYPE_CLASS_NUMBER&&cls!=InputType.TYPE_CLASS_PHONE)return false;
        if(cls==InputType.TYPE_CLASS_NUMBER&&variation==InputType.TYPE_NUMBER_VARIATION_PASSWORD)return false;
        if(cls==InputType.TYPE_CLASS_TEXT&&(variation==InputType.TYPE_TEXT_VARIATION_PASSWORD||variation==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD||variation==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))return false;
        return (e.imeOptions&EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)==0;
    }
    static boolean ready(){RemoteKeyboard k=instance;return k!=null&&k.focused;}
    static void deliver(JSONObject command,TouchService.Gate gate){
        RemoteKeyboard k=instance;if(k==null)return;
        k.main.post(()->{
            if(instance!=k||!gate.stillAllowed()||!k.focused||!allowedField(k.getCurrentInputEditorInfo()))return;
            InputConnection c=k.getCurrentInputConnection();if(c==null)return;
            if("type".equals(command.optString("kind"))){
                String text=command.optString("text","");if(text.length()>0&&text.codePointCount(0,text.length())<=500)c.commitText(text,1);
            } else if("erase".equals(command.optString("kind")))c.deleteSurroundingTextInCodePoints(1,0);
        });
    }
}
