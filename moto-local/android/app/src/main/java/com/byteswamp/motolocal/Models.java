package com.byteswamp.motolocal;

import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;

public final class Models extends Page {
    private TextView phone,system,model;
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        screen("Engines","Device services first · no automatic downloads");
        section("MOTOROLA");
        phone=card("");
        add(btn("Open Moto AI or app details",()->open(PhoneAI.launch(this))));
        add(text("Use the dedicated AI key for Motorola features. Launching Moto AI does not share your conversation. Its own processing may use the cloud.",14,MUTED));
        section("ANDROID ON-DEVICE PROMPTS");
        system=card("Checking AICore…");
        add(row(btn("Check now",this::check),btn("Install if offered",()->confirm("Request a system download?",
                "Android may download a large local model. Use Wi-Fi.",()->task(()->{
                    try(PhoneAI ai=new PhoneAI()){ai.download();return ai.inspect();}
                },system::setText)))));
        add(btn("Test system inference",()->{
            system.setText("Running one short prompt…");
            task(()->{
                try(PhoneAI ai=new PhoneAI()){
                    long start=android.os.SystemClock.elapsedRealtime();
                    String result=ai.ask("Reply with the word hello.",null,s->{});
                    return "AICore responded in "+(android.os.SystemClock.elapsedRealtime()-start)+" ms\n"+result;
                }
            },system::setText);
        }));
        section("CHAT ROUTING");
        model=card("");
        add(btn("Choose provider",()->choose("Use for chat",new String[]{"Automatic · AICore then imported model","Moto AI · review draft, then use the AI key","System prompt only","Imported model only"},i->{
            Engine.prefs(this).edit().putString("provider",new String[]{"auto","moto","system","file"}[i]).apply();
            refresh();
        })));
        section("OPTIONAL QWEN FALLBACK");
        add(text("Already have one of these official Q4_K_M files? Import it directly. Otherwise the browser can download one. Imports are verified by SHA-256.",15,MUTED));
        add(row(btn("0.5B · 491 MB",()->download("0.5")),btn("1.5B · 1.12 GB",()->download("1.5"))));
        add(primary("Import existing GGUF",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),8)));
        add(btn("Remove local model",()->confirm("Remove the imported copy?","The original file stays in your storage.",()->{
            if(Engine.file(this).delete()) Engine.prefs(this).edit().remove("hash").remove("results").remove("best").remove("measured").apply();
            refresh();
        })));
        add(btn("Run hardware tests",()->go(Hardware.class)));
        if(BuildConfig.FLAVOR.equals("bridge"))add(btn("Use existing Termux AI engine",()->go(TermuxActivity.class)));
    }
    @Override protected void onResume(){super.onResume();refresh();check();}
    private void refresh(){
        phone.setText(PhoneAI.inventory(this));
        String installed=Engine.installed(this);
        model.setText("Chat   "+Engine.route(this)+"\nImported   "+
            (installed.isEmpty()?"None imported":installed));
    }
    private void check(){
        system.setText("Checking Android AICore…");
        task(()->{
            try(PhoneAI ai=new PhoneAI()){return ai.inspect();}
            catch(Exception|LinkageError e){return "Prompt API unavailable or not initialized";}
        },system::setText);
    }
    private void download(String size){
        open(new Intent(Intent.ACTION_VIEW,Uri.parse("https://huggingface.co/Qwen/Qwen2.5-"+size+
            "B-Instruct-GGUF/resolve/main/qwen2.5-"+size+"b-instruct-q4_k_m.gguf?download=true")));
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(result==RESULT_OK && data!=null && data.getData()!=null){
            say("Verifying model · keep this page open");
            task(()->Engine.install(this,data.getData()),s->{say(s);refresh();});
        }
    }
}
