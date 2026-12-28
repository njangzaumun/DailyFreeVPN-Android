package com.dailyfreevpn.shop;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

// Profile storage excerpt. Unrelated app state methods are omitted.
final class Vault {
    private static final String ALIAS="dfv.profile.v2";
    private static SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey)store.getKey(ALIAS,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    static void save(Context context,String value) throws Exception {
        put(context,"tunnel","profile",value);
    }
    private static synchronized void put(Context context,String file,String slot,String value) throws Exception {
        Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.ENCRYPT_MODE,key());
        if(!slot.equals("profile")) aes.updateAAD(slot.getBytes(StandardCharsets.UTF_8));
        byte[] nonce=aes.getIV();
        byte[] data=aes.doFinal(value.getBytes(StandardCharsets.UTF_8));
        byte[] packet=Arrays.copyOf(nonce,nonce.length+data.length);
        System.arraycopy(data,0,packet,nonce.length,data.length);
        if (!context.getSharedPreferences(file,0).edit().putString(slot,
                Base64.getEncoder().encodeToString(packet)).commit()) throw new java.io.IOException();
    }
    static synchronized Profile load(Context context) throws Exception {
        String raw=get(context,"tunnel","profile");
        Access selected=Access.read(raw);
        if(selected!=null)return selected.profile;
        return raw==null?null:Profile.parse(raw);
    }
    private static synchronized String get(Context context,String file,String slot) throws Exception {
        String value=context.getSharedPreferences(file,0).getString(slot,null);
        if (value==null) return null;
        byte[] data=Base64.getDecoder().decode(value);
        Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,data,0,12));
        if(!slot.equals("profile")) aes.updateAAD(slot.getBytes(StandardCharsets.UTF_8));
        return new String(aes.doFinal(data,12,data.length-12),StandardCharsets.UTF_8);
    }
    static synchronized void clear(Context context) {
        context.getSharedPreferences("tunnel",0).edit().clear().apply();
    }
}
