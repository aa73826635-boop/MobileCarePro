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
    static final String[] NAMES={"فيروزي • المحيط","أزرق • الياقوت","بنفسجي • الشفق","ذهبي • الصحراء","أخضر • الزمرد"};
    private static final int[][] PALETTES={
        {BG,CARD,LINE,INK,MUTED,TEAL,BLUE},
        {0xff081627,0xff14293f,0xff34536d,0xfff3f8ff,0xffb0c5db,0xff79baff,0xff9fd9ff},
        {0xff171126,0xff2b2040,0xff594273,0xfff7f2ff,0xffcbb9de,0xffcfb0ff,0xfff0b6ec},
        {0xff1d170f,0xff302518,0xff6a5334,0xfffff8ec,0xffdcc8a7,0xffffc666,0xffffdd9c},
        {0xff0d1b17,0xff18342a,0xff38604c,0xfff0fff6,0xffb2d4c2,0xff78e6a7,0xffa8f4d1}
    };
    private static final int[] TOKENS={BG,CARD,LINE,INK,MUTED,TEAL,BLUE};
    final Activity a; final int palette;
    Design(Activity a){this.a=a;int v=a.getSharedPreferences("appearance",0).getInt("palette",0);palette=v>=0&&v<NAMES.length?v:0;}
    int color(int token){for(int i=0;i<TOKENS.length;i++)if(TOKENS[i]==token)return PALETTES[palette][i];return token;}
    void savePalette(int n){if(n>=0&&n<NAMES.length)a.getSharedPreferences("appearance",0).edit().putInt("palette",n).apply();}
    private int blend(int x,int y,float r){return Color.rgb((int)(Color.red(x)*(1-r)+Color.red(y)*r),(int)(Color.green(x)*(1-r)+Color.green(y)*r),(int)(Color.blue(x)*(1-r)+Color.blue(y)*r));}
    int d(int x){return Math.round(x*a.getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int fill,int round,int stroke){GradientDrawable g=new GradientDrawable();g.setColor(color(fill));g.setCornerRadius(d(round));if(stroke!=0)g.setStroke(d(1),color(stroke));return g;}
    GradientDrawable hero(){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{blend(color(CARD),color(TEAL),0.20f),color(BG),color(CARD)});g.setCornerRadius(d(24));g.setStroke(d(1),color(LINE));return g;}
    TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(a);t.setText(s);t.setTextSize(size);t.setTextColor(color(color));t.setGravity(Gravity.START);t.setLineSpacing(d(3),1.02f);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    LinearLayout col(){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);return l;}
    void add(LinearLayout p,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=d(gap);p.addView(v,lp);}
    LinearLayout card(LinearLayout p){LinearLayout c=col();c.setBackground(shape(CARD,20,LINE));c.setPadding(d(16),d(16),d(16),d(16));add(p,c,12);return c;}
    void heading(LinearLayout p,String s,String sub){add(p,label(s,19,TEAL,true),0);if(sub!=null&&!sub.isEmpty())add(p,label(sub,13,MUTED,false),6);}
    Button button(String title,boolean primary){Button b=new Button(a);b.setAllCaps(false);b.setText(title);b.setTextSize(14);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setMinHeight(d(50));b.setMinimumHeight(d(50));b.setPadding(d(13),d(10),d(13),d(10));b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{color(MUTED),primary?0xff15181e:color(INK)}));StateListDrawable bg=new StateListDrawable();bg.addState(new int[]{-android.R.attr.state_enabled},shape(CARD,13,LINE));bg.addState(new int[]{},shape(primary?TEAL:blend(color(CARD),color(LINE),0.4f),13,primary?0:LINE));b.setBackground(new RippleDrawable(ColorStateList.valueOf((color(TEAL)&0x00ffffff)|0x38000000),bg,null));return b;}
    Button button(LinearLayout p,String title,boolean primary){Button b=button(title,primary);add(p,b,9);return b;}
    EditText field(String hint,boolean numeric){EditText e=new EditText(a);e.setHint(hint);e.setTextColor(color(INK));e.setHintTextColor(color(MUTED));e.setSingleLine(true);e.setBackground(shape(BG,14,LINE));e.setMinHeight(d(54));e.setPadding(d(14),d(12),d(14),d(12));e.setTextSize(numeric?26:16);e.setGravity(Gravity.CENTER);e.setTextDirection(View.TEXT_DIRECTION_LTR);return e;}
    CheckBox check(String title){CheckBox c=new CheckBox(a);c.setText(title);c.setTextColor(color(INK));c.setTextSize(15);c.setButtonTintList(ColorStateList.valueOf(color(TEAL)));c.setMinHeight(d(48));c.setSaveEnabled(false);return c;}
    ScrollView root(LinearLayout body){ScrollView s=new ScrollView(a);s.setFillViewport(true);s.setBackgroundColor(color(BG));a.getWindow().setStatusBarColor(color(BG));a.getWindow().setNavigationBarColor(color(BG));s.setClipToPadding(false);body.setPadding(d(16),d(18),d(16),d(25));s.addView(body);if(Build.VERSION.SDK_INT>=30){s.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets in=i.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return i;});s.requestApplyInsets();}return s;}
}
