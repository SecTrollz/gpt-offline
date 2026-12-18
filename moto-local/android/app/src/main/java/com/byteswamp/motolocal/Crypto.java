package com.byteswamp.motolocal;

import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

final class Crypto {
    static byte[] seal(SecretKey key,byte[] plain) throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key);
        byte[] iv=c.getIV();
        if(iv.length!=12)throw new GeneralSecurityException("Invalid IV length");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(iv);out.write(c.doFinal(plain));return out.toByteArray();
    }
    static byte[] open(SecretKey key,byte[] blob) throws Exception {
        if(blob.length<28)throw new GeneralSecurityException("Truncated memory");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,blob,0,12));
        return c.doFinal(blob,12,blob.length-12);
    }
    private static SecretKey derive(char[] password,byte[] salt) throws Exception {
        PBEKeySpec spec=new PBEKeySpec(password,salt,600000,256);
        try{
            return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded(),"AES");
        } finally {spec.clearPassword();Arrays.fill(password,'\0');}
    }
    static byte[] backup(char[] password,byte[] plain) throws Exception {
        byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(salt);out.write(seal(derive(password,salt),plain));return out.toByteArray();
    }
    static byte[] restore(char[] password,byte[] blob) throws Exception {
        if(blob.length<44)throw new GeneralSecurityException("Invalid backup");
        return open(derive(password,Arrays.copyOf(blob,16)),Arrays.copyOfRange(blob,16,blob.length));
    }
}
