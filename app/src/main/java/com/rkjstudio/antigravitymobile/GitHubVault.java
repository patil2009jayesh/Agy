package com.rkjstudio.antigravitymobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Private app storage. Not a security boundary against compromised same-UID code. */
final class GitHubVault {
    private static final String KEY="rkj.agm.github.v1";
    private static final String RECORD="account.";
    private static final String ACTIVE="active";
    private final SharedPreferences store;
    GitHubVault(Context c){store=c.getSharedPreferences("github_profiles",Context.MODE_PRIVATE);}

    List<String> accounts(){
        List<String> out=new ArrayList<>();
        for(String k:store.getAll().keySet()){
            if(k.startsWith(RECORD)&&GitHubAccess.validLogin(k.substring(RECORD.length())))
                out.add(k.substring(RECORD.length()));
        }
        Collections.sort(out);return out;
    }
    String active(){
        String n=store.getString(ACTIVE,"");
        return GitHubAccess.validLogin(n)&&store.contains(RECORD+n)?n:"";
    }
    boolean select(String name){
        return GitHubAccess.validLogin(name)&&store.contains(RECORD+name)
            &&store.edit().putString(ACTIVE,name).commit();
    }
    boolean remove(String name){
        if(!GitHubAccess.validLogin(name))return false;
        SharedPreferences.Editor edit=store.edit().remove(RECORD+name);
        if(name.equals(active()))edit.remove(ACTIVE);
        return edit.commit();
    }
    private SecretKey key(boolean create) throws Exception {
        KeyStore system=KeyStore.getInstance("AndroidKeyStore");system.load(null);
        if(system.containsAlias(KEY))return (SecretKey)system.getKey(KEY,null);
        if(!create)throw new IllegalStateException("Missing vault key");
        KeyGenerator factory=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        factory.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).setKeySize(256).build());
        return factory.generateKey();
    }
    synchronized boolean put(String login,String token) throws Exception {
        if(!GitHubAccess.validLogin(login)||!GitHubAccess.validToken(token))return false;
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key(true));
        c.updateAAD(login.getBytes(StandardCharsets.UTF_8));
        byte[] plain=token.getBytes(StandardCharsets.US_ASCII);
        try{
            String iv=Base64.encodeToString(c.getIV(),Base64.NO_WRAP);
            String secret=Base64.encodeToString(c.doFinal(plain),Base64.NO_WRAP);
            return store.edit().putString(RECORD+login,iv+":"+secret).putString(ACTIVE,login).commit();
        }finally{Arrays.fill(plain,(byte)0);}
    }
    synchronized String get(String login) throws Exception {
        if(!GitHubAccess.validLogin(login))throw new IllegalArgumentException("Invalid account");
        String[] fields=store.getString(RECORD+login,"").split(":",-1);
        if(fields.length!=2)throw new IllegalStateException("Missing account");
        byte[] iv=Base64.decode(fields[0],Base64.NO_WRAP);
        if(iv.length!=12)throw new IllegalStateException("Invalid vault record");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,iv));
        c.updateAAD(login.getBytes(StandardCharsets.UTF_8));
        byte[] plain=c.doFinal(Base64.decode(fields[1],Base64.NO_WRAP));
        try{
            String token=new String(plain,StandardCharsets.US_ASCII);
            if(!GitHubAccess.validToken(token))throw new IllegalStateException("Invalid vault record");
            return token;
        }finally{Arrays.fill(plain,(byte)0);}
    }
}
