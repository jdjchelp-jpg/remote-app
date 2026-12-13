package com.example.universalremote.core.security

import android.content.Context
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class EncryptedVault(context:Context) {
 private val prefs=context.getSharedPreferences("remote_vault",Context.MODE_PRIVATE)
 private val alias="universal_remote_vault_key"
 private val key get()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}.getKey(alias,null) ?: KeyGenerator.getInstance("AES","AndroidKeyStore").apply{init(android.security.keystore.KeyGenParameterSpec.Builder(alias,android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE).build())}.generateKey()
 fun put(name:String,value:String){val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key);val packed=c.iv+c.doFinal(value.toByteArray());prefs.edit().putString(name,Base64.encodeToString(packed,Base64.NO_WRAP)).apply()}
 fun get(name:String):String?=prefs.getString(name,null)?.let{val packed=Base64.decode(it,Base64.NO_WRAP);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,packed.copyOfRange(0,12)));String(c.doFinal(packed.copyOfRange(12,packed.size)))}
 fun remove(name:String){prefs.edit().remove(name).apply()}
}
