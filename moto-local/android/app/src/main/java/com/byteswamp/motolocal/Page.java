package com.byteswamp.motolocal;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

abstract class Page extends Activity {
    static final int BG=0xff0b121c, PANEL=0xff172434, INK=0xffeff6ff, MUTED=0xffabc0d1,
            ACCENT=0xff98efcd, BLUE=0xffa6c9ff;
    final ExecutorService io=Executors.newSingleThreadExecutor();
    LinearLayout root,body;
    ScrollView scroll;
    TextView status;
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    TextView text(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setLineSpacing(0,1.12f);return t;
    }
    Button btn(String label,Runnable action){
        Button b=new Button(this);
        b.setText(label);b.setTextSize(14);b.setAllCaps(false);b.setTextColor(INK);
        b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setPadding(dp(10),dp(8),dp(10),dp(8));
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),shape(PANEL,18),null));
        b.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);action.run();});
        return b;
    }
    Button primary(String label,Runnable action){
        Button b=btn(label,action); b.setTextColor(BG);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33000000),shape(ACCENT,22),null));
        return b;
    }
    LinearLayout row(View... items){
        LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);
        for(View v:items){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(line.getChildCount()>0)lp.leftMargin=dp(7);
            line.addView(v,lp);
        }
        return line;
    }
    void add(View v){ put(body,v); }
    void put(LinearLayout container,View v){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(9);container.addView(v,lp);
    }
    void section(String label){
        TextView t=text(label,13,ACCENT);t.setLetterSpacing(.08f);t.setPadding(dp(2),dp(14),0,dp(1));add(t);
    }
    TextView card(String message){
        TextView t=text(message,16,INK);t.setBackground(shape(PANEL,18));
        t.setPadding(dp(16),dp(15),dp(16),dp(15));t.setTextIsSelectable(true);
        add(t);return t;
    }
    EditText field(String hint,int limit){
        EditText e=new EditText(this);e.setHint(hint);e.setTextColor(INK);e.setHintTextColor(MUTED);
        e.setMaxLines(6);e.setTextSize(16);e.setBackground(shape(0xff101d2c,16));
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        e.setPadding(dp(14),dp(13),dp(14),dp(13));
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        return e;
    }
    void screen(String title,String subtitle){
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setBackgroundDrawable(new ColorDrawable(BG));
        getWindow().setDecorFitsSystemWindows(false);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            Insets pad=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(17)+pad.left,dp(10)+pad.top,dp(17)+pad.right,dp(12)+pad.bottom);
            return WindowInsets.CONSUMED;
        });
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        if(this instanceof MainActivity){
            ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);
            bar.addView(logo,dp(42),dp(42));
        } else {
            Button back=btn("‹",this::finish);back.setContentDescription("Back");back.setTextSize(22);
            bar.addView(back,dp(48),dp(48));
        }
        TextView heading=text(title,23,INK);heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPadding(dp(12),0,0,0);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        if(this instanceof MainActivity)bar.addView(btn("Engines",()->go(Models.class)));
        root.addView(bar);
        status=text(subtitle,14,MUTED);status.setPadding(dp(3),dp(8),0,dp(6));root.addView(status);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(0,0,0,dp(12));
        scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    void bottom(){scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}
    void go(Class<?> page){open(new Intent(this,page));}
    void open(Intent intent){
        try{startActivity(intent);}catch(Exception e){say("This action isn’t available on your phone.");}
    }
    void ask(String content){ MainActivity.draft(this,content); }
    void say(String s){status.setText(s);}
    void ui(Runnable work){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())work.run();});}
    void confirm(String title,String message,Runnable action){
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("Continue",(d,w)->action.run()).setNegativeButton("Cancel",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
    }
    void choose(String title,String[] items,Consumer<Integer> selected){
        new AlertDialog.Builder(this).setTitle(title).setItems(items,(d,i)->selected.accept(i)).show();
    }
    <T> void task(Callable<T> work,Consumer<T> done){
        io.submit(()->{
            try {T value=work.call();ui(()->done.accept(value));}
            catch(Exception | LinkageError e){ui(()->say(error(e)));}
        });
    }
    static String error(Throwable e){
        return e instanceof java.io.IOException || e instanceof IllegalStateException ?
            Core.clip(String.valueOf(e.getMessage()),170) : "Unavailable · "+e.getClass().getSimpleName();
    }
    @Override protected void onDestroy(){io.shutdownNow();super.onDestroy();}
}
