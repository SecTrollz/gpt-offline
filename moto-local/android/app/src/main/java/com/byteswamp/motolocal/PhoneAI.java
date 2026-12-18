package com.byteswamp.motolocal;

import android.content.*;
import android.content.pm.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.provider.Settings;
import com.google.mlkit.genai.common.*;
import com.google.mlkit.genai.prompt.*;
import com.google.mlkit.genai.prompt.java.GenerativeModelFutures;
import java.util.concurrent.*;
import java.util.function.Consumer;

final class PhoneAI implements AutoCloseable {
    static final String MOTO="com.motorola.uxcore";
    private final GenerativeModelFutures model=GenerativeModelFutures.from(Generation.INSTANCE.getClient());
    private static <T> T await(Future<T> future,int seconds) throws Exception {
        try { return future.get(seconds,TimeUnit.SECONDS); }
        finally { if(!future.isDone()) future.cancel(true); }
    }
    int status() throws Exception { return await(model.checkStatus(),8); }
    static String availability(int s) {
        return switch(s) {
            case FeatureStatus.AVAILABLE -> "Ready";
            case FeatureStatus.DOWNLOADABLE -> "Model download available";
            case FeatureStatus.DOWNLOADING -> "Downloading";
            default -> "Unavailable on this firmware";
        };
    }
    String inspect() throws Exception {
        int state=status();
        String label=availability(state);
        if(state==FeatureStatus.AVAILABLE) {
            try { label+=" · "+await(model.getBaseModelName(),3); }
            catch(Exception ignored) {}
        }
        return label;
    }
    void download() throws Exception {
        if(status()!=FeatureStatus.DOWNLOADABLE) throw new IllegalStateException("No system download offered");
        await(model.download(new DownloadCallback(){}),900);
    }
    String ask(String prompt,Bitmap image,Consumer<String> stream) throws Exception {
        TextPart text=new TextPart(prompt);
        GenerateContentRequest request=(image==null ? new GenerateContentRequest.Builder(text)
                : new GenerateContentRequest.Builder(new ImagePart(image),text)).build();
        StringBuilder tokens=new StringBuilder();
        GenerateContentResponse response=await(model.generateContent(request,part->{
            synchronized(tokens){tokens.append(part);stream.accept(tokens.toString());}
        }),120);
        if(response.getCandidates().isEmpty()) throw new IllegalStateException("No system answer");
        return response.getCandidates().get(0).getText();
    }
    @Override public void close(){ model.getGenerativeModel().close(); }

    static Intent share(String input) {
        return new Intent(Intent.ACTION_SEND).setPackage(MOTO).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,input);
    }
    static boolean acceptsText(Context c) {
        return share("").resolveActivity(c.getPackageManager())!=null;
    }
    static Intent launch(Context c) {
        Intent launch=c.getPackageManager().getLaunchIntentForPackage(MOTO);
        return launch!=null ? launch : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+MOTO));
    }
    static String inventory(Context c) {
        PackageManager pm=c.getPackageManager();
        StringBuilder b=new StringBuilder();
        for(String[] item:new String[][]{{"Moto AI",MOTO},{"Moto AI Services","com.motorola.aiservices"},
                {"Action Core","com.motorola.actioncore"},{"Android AICore","com.google.android.aicore"}}) {
            b.append(item[0]).append("   ");
            try {
                PackageInfo p=pm.getPackageInfo(item[1],0);
                b.append(p.applicationInfo.enabled?p.versionName:"Disabled");
            } catch(PackageManager.NameNotFoundException e){b.append("Not visible");}
            b.append("\n");
        }
        return b+"Moto AI launcher   "+(pm.getLaunchIntentForPackage(MOTO)!=null?"Available":"Use AI key")+
                "\nText sharing to Moto AI   "+(acceptsText(c)?"Offered":"Not advertised");
    }
}
