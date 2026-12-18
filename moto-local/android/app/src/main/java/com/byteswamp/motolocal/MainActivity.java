package com.byteswamp.motolocal;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.util.concurrent.Future;

public class MainActivity extends Page {
    private EditText prompt;
    private TextView reply;
    private String history="",last="",lastExchange="";
    private Voice voice;
    private Future<?> job;
    private int generation,mode;
    private View intro;

    public static final class Draft extends MainActivity {}
    static void draft(Context c,String content){
        c.startActivity(new Intent(c,Draft.class).putExtra("draft",Core.clip(content,Core.MAX_TEXT)));
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        screen("Moto Local","Private session   /   Saved only when you choose");
        prompt=field("Ask or dictate a question",Core.MAX_TEXT);
        voice=new Voice(this,s->prompt.append((prompt.length()==0?"":"\n")+s));
        welcome();
        if(this instanceof Draft) prompt.setText(getIntent().getStringExtra("draft"));
        put(root,prompt);
        put(root,row(btn("Voice",this::dictate),btn("Stop",this::stop),primary("Send",this::send)));
        put(root,row(btn("Scan",()->go(Studio.class)),btn("Memory",()->go(Vault.class)),
            btn("Tools",()->go(Tools.class)),btn("More",this::more)));
    }
    private void welcome(){
        TextView t=card("What would you like to do?\n\nAsk a question, scan a document or turn a meeting into a short briefing.");
        t.setTextSize(19);
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff194e50,0xff1e2c45,0xff252842});
        gradient.setCornerRadius(dp(24));t.setBackground(gradient);
        intro=t;
        add(row(btn("Moto AI",this::motorola),btn("Hardware",()->go(Hardware.class))));
        add(text("The AI key stays with Motorola. Engines checks which local models can answer here.",14,MUTED));
    }
    private void motorola(){
        String text=prompt.getText().toString().trim();
        if(text.isEmpty())open(PhoneAI.launch(this));
        else MotoHandoff.offer(this,text);
    }
    private void more(){
        String[] items={"Read last answer aloud","Save last exchange","Save draft to Memory","Extract key sentences",
            "Send draft to Moto AI…","Clear conversation","About Moto Local"};
        choose("Conversation",items,i->{
            String draft=prompt.getText().toString().trim();
            switch(i){
                case 0 -> voice.speak(last);
                case 1 -> Vault.save(this,lastExchange);
                case 2 -> Vault.save(this,draft);
                case 3 -> {if(!draft.isBlank())card(Core.digest(draft));bottom();}
                case 4 -> motorola();
                case 5 -> {stop();body.removeAllViews();history=last=lastExchange="";prompt.setText("");welcome();say("Conversation cleared.");}
                case 6 -> task(()->Core.read(getAssets().open("THIRD-PARTY.txt"),8000),s->{
                    card("Moto Local "+BuildConfig.VERSION_NAME+"\n"+getString(R.string.copyright_notice)+"\n\n"+s);bottom();
                });
            }
        });
    }
    private void dictate(){
        choose("On-device speech",new String[]{"Dictate once","Meeting notes · up to 15 minutes","Listen for “Hey Local” while open"},i->{
            mode=i;
            if(i==0)mic();
            else confirm("Start foreground listening?","Get consent from everyone present. Only recognized text is kept in this draft. Pauses can cause missed words. Tap Stop or leave the app to end.",this::mic);
        });
    }
    private void mic(){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},42);
        else voice.start(mode);
    }
    @Override public void onRequestPermissionsResult(int code,String[] keys,int[] grants){
        super.onRequestPermissionsResult(code,keys,grants);
        if(code==42 && grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED)voice.start(mode);
    }
    private void send(){
        if(job!=null)return;
        String question=prompt.getText().toString().trim();
        if(question.isEmpty()){say("Enter a question first.");return;}
        voice.stop();
        if("moto".equals(Engine.prefs(this).getString("provider","auto"))){
            MotoHandoff.offer(this,question);return;
        }
        if(intro!=null){body.removeAllViews();intro=null;}
        if(body.getChildCount()>=24) {body.removeViewAt(0);body.removeViewAt(0);}
        TextView mine=card(question);mine.setTextColor(ACCENT);
        reply=card("…");bottom();prompt.setText("");
        int id=++generation;
        String previous=history;
        job=io.submit(()->{
            try{
                String result=Engine.answer(this,previous,question,null,
                    s->ui(()->{if(id==generation)say(s);}),
                    s->ui(()->{if(id==generation){reply.setText(s);bottom();}}));
                ui(()->{
                    if(id!=generation)return;
                    job=null;last=result;reply.setText(result);
                    lastExchange="User: "+question+"\nAssistant: "+result;
                    history="User: "+Core.clip(question,650)+"\nAssistant: "+Core.clip(result,850);
                    bottom();
                });
            }catch(Exception|LinkageError e){
                ui(()->{if(id==generation){
                    job=null;reply.setText(error(e));say("Request stopped · draft restored if empty");
                    if(prompt.length()==0)prompt.setText(question);
                    add(row(btn("Use Moto AI",()->MotoHandoff.offer(this,question)),btn("Local engines",()->go(Models.class))));
                    bottom();
                }});
            }
        });
    }
    private void stop(){
        generation++;voice.stop();
        if(job!=null){job.cancel(true);job=null;if(reply.getText().toString().equals("…"))reply.setText("Stopped");}
        say("Stopped");
    }
    @Override protected void onResume(){
        super.onResume();
        if(job==null)say(Engine.route(this)+"  /  Private session");
    }
    @Override protected void onStop(){stop();super.onStop();}
    @Override protected void onDestroy(){voice.release();super.onDestroy();}
}
