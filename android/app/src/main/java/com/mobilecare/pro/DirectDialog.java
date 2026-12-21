package com.mobilecare.pro;
import android.app.Activity;
import android.app.AlertDialog;
import android.widget.*;
import android.text.InputType;

final class DirectDialog {
    interface Submit {void accept(String address,String label);}
    static void show(Activity a,Submit submit){
        Design d=new Design(a);LinearLayout body=d.col();body.setPadding(d.d(18),d.d(10),d.d(18),d.d(10));
        d.add(body,d.label("انسخ عنوان LAN الظاهر في الكمبيوتر مع المنفذ، ثم بصمة التحقق الظاهرة تحته. هذا المسار لا يحتاج الاكتشاف التلقائي.",14,Design.MUTED,false),0);
        EditText host=d.field("192.168.1.10:8765",false);host.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);d.add(body,host,10);
        EditText label=d.field("ABCD-1234-EF56-7890",false);label.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);d.add(body,label,10);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("اتصال مباشر وآمن").setView(body).setNegativeButton("إلغاء",null).setPositiveButton("تحقق واتصل",null).create();
        dialog.setOnShowListener(x->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String h,l;
            try{h=DirectConnection.address(host.getText().toString());}catch(Exception e){host.setError("أدخل عنواناً محلياً ومنفذاً صالحاً");return;}
            try{l=DirectConnection.label(label.getText().toString());}catch(Exception e){label.setError("أدخل بصمة التحقق من الكمبيوتر (16 خانة)");return;}
            dialog.dismiss();submit.accept(h,l);
        }));dialog.show();
    }
}
