package com.mobilecare.pro;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

/** Native design system: high contrast, accessible text, real ripple states,
 * adaptive vertical scrolling and RTL; no additional dependencies. */
final class Design {
    static final int BG=0xff091423,CARD=0xff122438,LINE=0xff28425b,INK=0xfff2f7ff,MUTED=0xffa9bfd1,TEAL=0xff35ddca,BLUE=0xff56aafb,RED=0xffffa49f;
    final Activity a; Design(Activity a){this.a=a;}
    int d(int x){return Math.round(x*a.getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int fill,int round,int stroke){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(d(round));if(stroke!=0)g.setStroke(d(1),stroke);return g;}
    GradientDrawable hero(){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff183d54,0xff0b2637,0xff122438});g.setCornerRadius(d(24));g.setStroke(d(1),0xff31546d);return g;}
    TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(a);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.START);t.setLineSpacing(d(3),1.02f);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    LinearLayout col(){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);return l;}
    void add(LinearLayout p,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=d(gap);p.addView(v,lp);}
    LinearLayout card(LinearLayout p){LinearLayout c=col();c.setBackground(shape(CARD,20,LINE));c.setPadding(d(16),d(16),d(16),d(16));add(p,c,12);return c;}
    void heading(LinearLayout p,String s,String sub){add(p,label(s,19,INK,true),0);if(sub!=null&&!sub.isEmpty())add(p,label(sub,13,MUTED,false),6);}
    Button button(String title,boolean primary){Button b=new Button(a);b.setAllCaps(false);b.setText(title);b.setTextSize(14);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setMinHeight(d(50));b.setMinimumHeight(d(50));b.setPadding(d(13),d(10),d(13),d(10));b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xff8095a7,primary?0xff082328:INK}));StateListDrawable bg=new StateListDrawable();bg.addState(new int[]{-android.R.attr.state_enabled},shape(0xff182a39,13,LINE));bg.addState(new int[]{},shape(primary?TEAL:0xff20384c,13,primary?0:LINE));b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x3856aafb),bg,null));return b;}
    Button button(LinearLayout p,String title,boolean primary){Button b=button(title,primary);add(p,b,9);return b;}
    EditText field(String hint,boolean numeric){EditText e=new EditText(a);e.setHint(hint);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setSingleLine(true);e.setBackground(shape(0xff091a2a,14,LINE));e.setMinHeight(d(54));e.setPadding(d(14),d(12),d(14),d(12));e.setTextSize(numeric?26:16);e.setGravity(Gravity.CENTER);e.setTextDirection(View.TEXT_DIRECTION_LTR);return e;}
    CheckBox check(String title){CheckBox c=new CheckBox(a);c.setText(title);c.setTextColor(INK);c.setTextSize(15);c.setButtonTintList(ColorStateList.valueOf(TEAL));c.setMinHeight(d(48));c.setSaveEnabled(false);return c;}
    ScrollView root(LinearLayout body){ScrollView s=new ScrollView(a);s.setFillViewport(true);s.setBackgroundColor(BG);s.setClipToPadding(false);body.setPadding(d(16),d(18),d(16),d(25));s.addView(body);if(Build.VERSION.SDK_INT>=30){s.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets in=i.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return i;});s.requestApplyInsets();}return s;}
}
