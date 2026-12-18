package com.byteswamp.motolocal;

import android.content.Context;
import android.security.keystore.*;
import android.util.AtomicFile;
import java.io.*;
import java.security.KeyStore;
import javax.crypto.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Memory {
    private static final String ALIAS="moto.memory.v1";
    private static SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
        KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(90,KeyProperties.AUTH_BIOMETRIC_STRONG|KeyProperties.AUTH_DEVICE_CREDENTIAL)
            .setUnlockedDeviceRequired(true).build());
        return gen.generateKey();
    }
    static final int LIMIT=4000000;
    static final class Store {
        final AtomicFile file;
        Store(Context c){file=new AtomicFile(new File(c.getNoBackupFilesDir(),"vault.v1"));}
        JSONArray load() throws Exception {
            try{return new JSONArray(new String(Crypto.open(key(),file.readFully()),UTF_8));}
            catch(FileNotFoundException absent){return new JSONArray();}
        }
        void write(JSONArray rows) throws Exception {
            byte[] data=rows.toString().getBytes(UTF_8);
            if(data.length>LIMIT || rows.length()>500)throw new IOException("Memory full. Export and remove old notes.");
            byte[] sealed=Crypto.seal(key(),data);
            FileOutputStream out=file.startWrite();
            try{out.write(sealed);file.finishWrite(out);}
            catch(Exception e){file.failWrite(out);throw e;}
        }
    }
    static synchronized JSONArray edit(Context c,String add,long remove,JSONArray merge) throws Exception {
        Store store=new Store(c);JSONArray all=store.load();
        int days=Engine.prefs(c).getInt("days",0);
        long cutoff=days==0?0:System.currentTimeMillis()-days*86400000L;
        boolean write=false;
        if(merge!=null)for(int i=0;i<merge.length();i++){
            JSONObject note=merge.getJSONObject(i);
            if(note.getString("body").length()>Core.MAX_TEXT)throw new IOException("Invalid note");
            all.put(note);write=true;
        }
        if(!add.isEmpty()){
            all.put(new JSONObject().put("body",Core.clip(add,Core.MAX_TEXT)).put("time",System.currentTimeMillis()));
            write=true;
        }
        java.util.Set<Long> ids=new java.util.HashSet<>();
        for(int i=0;i<all.length();i++){
            long t=all.getJSONObject(i).getLong("time");
            if(t<cutoff || t==remove || !ids.add(t)){all.remove(i--);write=true;}
        }
        if(write)store.write(all);
        return all;
    }
}
