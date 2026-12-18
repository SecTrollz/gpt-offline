package com.byteswamp.motolocal;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;

// Outside apps can propose only a draft. No automatic inference or storage.
public final class Incoming extends Page {
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);screen("Shared item","Review before opening");
        Intent i=getIntent();
        try{
            if(Intent.ACTION_SEND.equals(i.getAction()) && "text/plain".equals(i.getType())){
                CharSequence chars=i.getCharSequenceExtra(Intent.EXTRA_TEXT);
                if(chars!=null){
                    String text=Core.clip(chars.toString(),Core.MAX_TEXT);
                    card(text);add(primary("Use as draft",()->{ask(text);finish();}));return;
                }
            }else if(Intent.ACTION_SEND.equals(i.getAction()) && i.getType()!=null && i.getType().startsWith("image/")){
                Uri uri=i.getParcelableExtra(Intent.EXTRA_STREAM);
                if(uri!=null && "content".equals(uri.getScheme()) && !uri.getAuthority().equals(getPackageName()+".capture")){
                    add(primary("Open image in Studio",()->{
                        open(new Intent(this,Studio.class).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                        finish();
                    }));return;
                }
            }
        }catch(RuntimeException ignored){}
        say("Unsupported shared item.");
    }
}
