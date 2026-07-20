package com.example.imnearhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * IP/логин/пароль роутера и список правил SSID -> команда.
 * Пароль шифруется через Android Keystore (AES/GCM). EncryptedSharedPreferences
 * (androidx.security) сознательно не используется — библиотека deprecated
 * с апреля 2025, а нам к тому же и Maven недоступен для её загрузки.
 */
public class CredentialsStore {

    public static class RouterConfig {
        public final String host;
        public final int port;
        public final String username;
        public final String password;

        public RouterConfig(String host, int port, String username, String password) {
            this.host = host;
            this.port = port;
            this.username = username;
            this.password = password;
        }
    }

    public static class TriggerRule {
        public final String ssid;
        public final String command;
        public final String label;

        public TriggerRule(String ssid, String command, String label) {
            this.ssid = ssid;
            this.command = command;
            this.label = label;
        }
    }

    private final SharedPreferences prefs;
    private static final String KEY_ALIAS = "imnearhome_master_key";

    public CredentialsStore(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences("router_config", Context.MODE_PRIVATE);
    }

    public RouterConfig getRouterConfig() {
        String host = prefs.getString("router_host", null);
        String username = prefs.getString("router_user", null);
        if (host == null || username == null) return null;
        int port = prefs.getInt("router_port", 22);
        String password = readPassword();
        if (password == null) return null;
        return new RouterConfig(host, port, username, password);
    }

    public void saveRouterConfig(String host, int port, String username, String password) {
        prefs.edit()
                .putString("router_host", host)
                .putInt("router_port", port)
                .putString("router_user", username)
                .apply();
        writePassword(password);
    }

    public List<TriggerRule> getRules() {
        List<TriggerRule> result = new ArrayList<TriggerRule>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("rules", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                result.add(new TriggerRule(
                        obj.getString("ssid"), obj.getString("command"), obj.getString("label")));
            }
        } catch (JSONException ignored) {
        }
        return result;
    }

    public TriggerRule findRule(String ssid) {
        for (TriggerRule r : getRules()) {
            if (r.ssid.equals(ssid)) return r;
        }
        return null;
    }

    public void saveRules(List<TriggerRule> rules) {
        JSONArray arr = new JSONArray();
        for (TriggerRule r : rules) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("ssid", r.ssid);
                obj.put("command", r.command);
                obj.put("label", r.label);
                arr.put(obj);
            } catch (JSONException ignored) {
            }
        }
        prefs.edit().putString("rules", arr.toString()).apply();
    }

    private SecretKey getOrCreateSecretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        SecretKey existing = (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        if (existing != null) return existing;

        KeyGenerator generator =
                KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }

    private void writePassword(String password) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey());
            byte[] encrypted = cipher.doFinal(password.getBytes("UTF-8"));
            prefs.edit()
                    .putString("pwd_iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                    .putString("pwd_data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                    .apply();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private String readPassword() {
        String ivB64 = prefs.getString("pwd_iv", null);
        String dataB64 = prefs.getString("pwd_data", null);
        if (ivB64 == null || dataB64 == null) return null;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            GCMParameterSpec spec = new GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP));
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec);
            return new String(cipher.doFinal(Base64.decode(dataB64, Base64.NO_WRAP)), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }
}
