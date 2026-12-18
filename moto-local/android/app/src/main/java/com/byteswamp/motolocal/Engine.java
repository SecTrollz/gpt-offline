package com.byteswamp.motolocal;

import android.app.ActivityManager;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import com.google.mlkit.genai.common.FeatureStatus;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;

import static java.nio.charset.StandardCharsets.UTF_8;

final class Engine {
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("engine",0);}
    static String route(Context c){
        return switch(prefs(c).getString("provider","auto")){
            case "moto" -> "Moto AI · review first";
            case "file" -> "Imported model";
            case "system" -> "Android AICore";
            default -> "Automatic · device first";
        };
    }
    static File file(Context c){return new File(c.getNoBackupFilesDir(),"model.gguf");}
    static String installed(Context c) {
        return file(c).exists()?Core.model(prefs(c).getString("hash","")):"";
    }
    static synchronized String install(Context c,Uri uri) throws Exception {
        File temp=File.createTempFile("import",".partial",c.getNoBackupFilesDir());
        try {
            String hash;
            try(InputStream in=c.getContentResolver().openInputStream(uri);
                FileOutputStream out=new FileOutputStream(temp)){
                hash=Core.copy(in,out,1117320736L);
                out.getFD().sync();
            }
            String name=Core.model(hash);
            if(name.isEmpty()) throw new IOException("Checksum mismatch. Select an original Qwen Q4_K_M file from Models.");
            if(!temp.renameTo(file(c))) throw new IOException("Could not store model");
            prefs(c).edit().putString("hash",hash).remove("best").remove("measured").remove("results").apply();
            return "Verified and installed "+name;
        } finally { temp.delete(); }
    }
    static ActivityManager.MemoryInfo memory(Context c){
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
        c.getSystemService(ActivityManager.class).getMemoryInfo(m);
        return m;
    }
    static int profile(Context c,int preferred) {
        PowerManager power=c.getSystemService(PowerManager.class);
        ActivityManager.MemoryInfo m=memory(c);
        int mb=(int)((m.availMem-m.threshold)/1048576);
        if(m.lowMemory || mb<file(c).length()/1048576+350) return 0;
        return Core.profile(power.isPowerSaveMode(),power.getCurrentThermalStatus(),mb,preferred);
    }
    static String answer(Context c,String history,String request,Bitmap image,Consumer<String> progress,
                         Consumer<String> stream) throws Exception {
        String mode=prefs(c).getString("provider","auto");
        String why="System prompt unavailable";
        // The Motorola route is a reviewed handoff only, never an implicit IPC.
        if(!mode.equals("file")){
            progress.accept("Checking Android’s local prompt service…");
            boolean started=false;
            try(PhoneAI service=new PhoneAI()){
                int status=service.status();
                if(status==FeatureStatus.AVAILABLE) {
                    started=true;
                    progress.accept("Android AICore · on device");
                    return service.ask(Core.SYSTEM+"\n"+history+"\n"+request,image,stream);
                }
                why=PhoneAI.availability(status);
            } catch(InterruptedException e){throw e;}
            catch(Exception | LinkageError e){
                if(started) throw new IOException("System generation stopped. Check the request, available features or system quota.");
            }
        }
        if(image!=null) throw new IOException("System vision unavailable. Use the extracted text and labels instead.");
        if(mode.equals("system")) throw new IOException(why);
        if(installed(c).isEmpty()) throw new IOException(why+". Open Engines to select a local model or use the Moto AI key.");
        int selected=profile(c,prefs(c).getInt("best",2));
        if(selected==0) throw new IOException("Low RAM or high heat. Wait for the phone to cool or close other apps.");
        String prompt=Core.chat(history,request);
        progress.accept(installed(c)+" · "+label(selected));
        try {return run(c,prompt,selected,selected==2?256:512,stream).text;}
        catch(IllegalStateException e) {
            if(selected!=-1 || Thread.currentThread().isInterrupted() || profile(c,2)==0) throw e;
            prefs(c).edit().remove("best").apply();
            progress.accept("Vulkan stopped · retrying on CPU");
            return run(c,prompt,2,256,stream).text;
        }
    }
    static String label(int p){return p==-1?"Vulkan requested":"CPU × "+p;}
    record Result(String text,int count,long ms) {}
    private static synchronized Result run(Context c,String prompt,int p,int budget,Consumer<String> stream) throws Exception {
        PowerManager power=c.getSystemService(PowerManager.class);
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        long start=SystemClock.elapsedRealtime();
        int tokens=Native.generate(file(c).getAbsolutePath().getBytes(UTF_8),prompt.getBytes(UTF_8),
                p==-1?3:p,budget,p==-1,part->{
                    if(Thread.currentThread().isInterrupted() || power.getCurrentThermalStatus()>=3) return false;
                    if(part.length>0){
                        buffer.write(part,0,part.length);
                        String soFar=new String(buffer.toByteArray(),UTF_8);
                        if(!soFar.endsWith("\ufffd"))stream.accept(soFar);
                    }
                    return true;
                });
        if(Thread.currentThread().isInterrupted()) throw new InterruptedException();
        if(power.getCurrentThermalStatus()>=3) throw new IOException("Stopped to cool your phone");
        if(tokens==0) throw new IllegalStateException("No tokens generated");
        return new Result(new String(buffer.toByteArray(),UTF_8),tokens,Math.max(1,SystemClock.elapsedRealtime()-start));
    }
    static String benchmark(Context c,Consumer<String> notify) throws Exception {
        if(c.getSystemService(PowerManager.class).getCurrentThermalStatus()>=2)
            throw new IOException("Please wait until your phone cools down.");
        StringBuilder result=new StringBuilder("NNAPI · ").append(Native.accelerators(true)).append("\n");
        String gpu=Native.gpu();
        result.append("Vulkan · ").append(gpu.isEmpty()?"No provider":gpu).append("\n");
        if(installed(c).isEmpty()){
            result.append("Import a model to measure local generation.");
            prefs(c).edit().putString("results",result.toString()).apply();
            return result.toString();
        }
        String prompt=Core.chat("","Write a long numbered list of world capitals, one per line.");
        double fastest=0;
        int best=2;
        for(int p:new int[]{2,4,-1}){
            if((p==-1 && gpu.isEmpty()) || profile(c,p)!=p) continue;
            notify.accept("Benchmarking "+label(p)+"…");
            try {
                Result sample=run(c,prompt,p,32,ignored->{});
                double speed=sample.count*1000.0/sample.ms;
                result.append(String.format(Locale.US,"%s · %d tokens in %d ms · %.1f tok/s%n",
                        label(p),sample.count,sample.ms,speed));
                if(sample.count==32 && speed>fastest){best=p;fastest=speed;}
            } catch(IllegalStateException e){ result.append(label(p)).append(" failed\n"); }
        }
        result.append("Includes load and prefill. ").append(fastest>0?"Selected "+label(best):"No comparable runs");
        prefs(c).edit().putInt("best",best).putInt("measured",best).putString("results",result.toString()).apply();
        return result.toString();
    }
}
