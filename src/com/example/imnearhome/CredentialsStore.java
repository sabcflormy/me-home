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
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Роутеры (с алиасами и несколькими адресами на роутер — основной + резервные)
 * и правила SSID -> роутер + команда. Пароль каждого роутера шифруется через
 * Android Keystore (AES/GCM), общим мастер-ключом на всё приложение.
 *
 * До этой версии был только ОДИН общий роутер (router_host/router_user/...).
 * При первом запуске после обновления старый формат автоматически
 * переносится в новый как первый профиль с алиасом "Роутер" — см. migrateIfNeeded().
 */
public class CredentialsStore {

    public static class RouterAddress {
        public final String host;
        public final int port;
        public final String label;

        public RouterAddress(String host, int port, String label) {
            this.host = host;
            this.port = port;
            this.label = label;
        }
    }

    public static class RouterProfile {
        public final String id;
        public final String alias;
        public final String username;
        public final String password;
        public final List<RouterAddress> addresses;

        public RouterProfile(String id, String alias, String username, String password, List<RouterAddress> addresses) {
            this.id = id;
            this.alias = alias;
            this.username = username;
            this.password = password;
            this.addresses = addresses;
        }

        public RouterAddress primaryAddress() {
            return addresses.isEmpty() ? null : addresses.get(0);
        }
    }

    public static class TriggerRule {
        public static final String EXEC_SSH = "SSH";
        public static final String EXEC_LOCAL = "LOCAL";

        public final String id;
        public final List<String> ssids;
        public final String routerId;
        public final String command;
        public final String label;
        public final String executionMode;

        public TriggerRule(String id, List<String> ssids, String routerId, String command, String label, String executionMode) {
            this.id = id;
            this.ssids = ssids;
            this.routerId = routerId;
            this.command = command;
            this.label = label;
            this.executionMode = executionMode == null ? EXEC_SSH : executionMode;
        }

        public boolean matchesSsid(String ssid) {
            return ssids != null && ssids.contains(ssid);
        }
    }

    private final SharedPreferences prefs;
    private static final String KEY_ALIAS = "imnearhome_master_key";

    public CredentialsStore(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences("router_config", Context.MODE_PRIVATE);
        migrateIfNeeded();
    }

    // ---------- Миграция со старой версии (один общий роутер) ----------

    private void migrateIfNeeded() {
        boolean alreadyMigrated = prefs.contains("routers");
        String oldHost = prefs.getString("router_host", null);
        if (alreadyMigrated || oldHost == null) return;

        String oldUser = prefs.getString("router_user", null);
        int oldPort = prefs.getInt("router_port", 22);
        String oldPassword = readPasswordRaw("pwd_iv", "pwd_data");

        String newId = UUID.randomUUID().toString();
        List<RouterAddress> addresses = new ArrayList<RouterAddress>();
        addresses.add(new RouterAddress(oldHost, oldPort, "Основной"));
        RouterProfile migrated = new RouterProfile(newId, "Роутер", oldUser,
                oldPassword == null ? "" : oldPassword, addresses);

        List<RouterProfile> routers = new ArrayList<RouterProfile>();
        routers.add(migrated);
        saveRouters(routers);

        // Старые правила ссылались на единственный роутер неявно — привязываем их к нему.
        List<TriggerRule> rules = getRules();
        if (!rules.isEmpty()) {
            List<TriggerRule> migratedRules = new ArrayList<TriggerRule>();
            for (TriggerRule r : rules) {
                String rid = (r.routerId == null || r.routerId.length() == 0) ? newId : r.routerId;
                migratedRules.add(new TriggerRule(r.id, r.ssids, rid, r.command, r.label, r.executionMode));
            }
            saveRules(migratedRules);
        }
    }

    // ---------- Роутеры ----------

    public List<RouterProfile> getRouters() {
        List<RouterProfile> result = new ArrayList<RouterProfile>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("routers", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                List<RouterAddress> addresses = new ArrayList<RouterAddress>();
                JSONArray addrArr = obj.getJSONArray("addresses");
                for (int j = 0; j < addrArr.length(); j++) {
                    JSONObject a = addrArr.getJSONObject(j);
                    addresses.add(new RouterAddress(a.getString("host"), a.getInt("port"), a.getString("label")));
                }
                String password = decrypt(obj.optString("pwd_iv", null), obj.optString("pwd_data", null));
                result.add(new RouterProfile(obj.getString("id"), obj.getString("alias"),
                        obj.getString("username"), password == null ? "" : password, addresses));
            }
        } catch (JSONException ignored) {
        }
        return result;
    }

    public RouterProfile findRouter(String id) {
        if (id == null) return null;
        for (RouterProfile r : getRouters()) {
            if (r.id.equals(id)) return r;
        }
        return null;
    }

    public void saveRouters(List<RouterProfile> routers) {
        JSONArray arr = new JSONArray();
        for (RouterProfile r : routers) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", r.id);
                obj.put("alias", r.alias);
                obj.put("username", r.username);
                String[] enc = encrypt(r.password);
                obj.put("pwd_iv", enc[0]);
                obj.put("pwd_data", enc[1]);
                JSONArray addrArr = new JSONArray();
                for (RouterAddress a : r.addresses) {
                    JSONObject ao = new JSONObject();
                    ao.put("host", a.host);
                    ao.put("port", a.port);
                    ao.put("label", a.label);
                    addrArr.put(ao);
                }
                obj.put("addresses", addrArr);
                arr.put(obj);
            } catch (JSONException ignored) {
            }
        }
        prefs.edit().putString("routers", arr.toString()).apply();
    }

    // ---------- Правила ----------

    public List<TriggerRule> getRules() {
        List<TriggerRule> result = new ArrayList<TriggerRule>();
        boolean needsResave = false;
        try {
            JSONArray arr = new JSONArray(prefs.getString("rules", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);

                List<String> ssids = new ArrayList<String>();
                if (obj.has("ssids")) {
                    JSONArray ssidArr = obj.getJSONArray("ssids");
                    for (int j = 0; j < ssidArr.length(); j++) {
                        ssids.add(ssidArr.getString(j));
                    }
                } else if (obj.has("ssid")) {
                    ssids.add(obj.getString("ssid"));
                    needsResave = true;
                }

                String id = obj.optString("id", "");
                if (id.length() == 0) {
                    id = UUID.randomUUID().toString();
                    needsResave = true;
                }

                result.add(new TriggerRule(
                        id,
                        ssids,
                        obj.optString("routerId", null),
                        obj.getString("command"),
                        obj.getString("label"),
                        obj.optString("executionMode", TriggerRule.EXEC_SSH)));
            }
        } catch (JSONException ignored) {
        }
        if (needsResave) {
            saveRules(result);
        }
        return result;
    }

    public TriggerRule findRuleForSsid(String ssid) {
        for (TriggerRule r : getRules()) {
            if (r.matchesSsid(ssid)) return r;
        }
        return null;
    }

    public void saveRules(List<TriggerRule> rules) {
        JSONArray arr = new JSONArray();
        for (TriggerRule r : rules) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", r.id == null ? UUID.randomUUID().toString() : r.id);
                JSONArray ssidArr = new JSONArray();
                for (String s : r.ssids) ssidArr.put(s);
                obj.put("ssids", ssidArr);
                obj.put("routerId", r.routerId == null ? "" : r.routerId);
                obj.put("command", r.command);
                obj.put("label", r.label);
                obj.put("executionMode", r.executionMode);
                arr.put(obj);
            } catch (JSONException ignored) {
            }
        }
        prefs.edit().putString("rules", arr.toString()).apply();
    }

    // ---------- Шифрование через Android Keystore ----------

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

    /** Возвращает {ivBase64, dataBase64}. */
    private String[] encrypt(String plain) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey());
            byte[] encrypted = cipher.doFinal(plain.getBytes("UTF-8"));
            return new String[]{
                    Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP),
                    Base64.encodeToString(encrypted, Base64.NO_WRAP)
            };
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private String decrypt(String ivB64, String dataB64) {
        if (ivB64 == null || dataB64 == null || ivB64.length() == 0 || dataB64.length() == 0) return null;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            GCMParameterSpec spec = new GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP));
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec);
            return new String(cipher.doFinal(Base64.decode(dataB64, Base64.NO_WRAP)), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    private String readPasswordRaw(String ivKey, String dataKey) {
        return decrypt(prefs.getString(ivKey, null), prefs.getString(dataKey, null));
    }

    // ---------- "Все другие" — лог вообще всех подключений ----------

    public static class CatchAllConfig {
        public final boolean enabled;
        public final String routerId; // null/пусто = без отправки по SFTP, только локальный лог
        public final String remotePath;

        public CatchAllConfig(boolean enabled, String routerId, String remotePath) {
            this.enabled = enabled;
            this.routerId = routerId;
            this.remotePath = remotePath;
        }
    }

    public CatchAllConfig getCatchAllConfig() {
        return new CatchAllConfig(
                prefs.getBoolean("catchall_enabled", false),
                prefs.getString("catchall_router_id", null),
                prefs.getString("catchall_remote_path", "/root/all_connections.txt"));
    }

    public void saveCatchAllConfig(boolean enabled, String routerId, String remotePath) {
        prefs.edit()
                .putBoolean("catchall_enabled", enabled)
                .putString("catchall_router_id", routerId == null ? "" : routerId)
                .putString("catchall_remote_path", remotePath)
                .apply();
    }
    // ---------- Звук и вибрация (FeedbackConfig) ----------

    public static class FeedbackConfig {
        // Звук успеха
        public final boolean soundSuccessEnabled;
        public final String  soundSuccessUri;
        public final int     soundSuccessVolume;     // 0-100
        public final boolean soundSuccessScreenOffOnly;
        // Звук потери сети
        public final boolean soundLostEnabled;
        public final String  soundLostUri;
        public final int     soundLostVolume;        // 0-100
        public final boolean soundLostScreenOffOnly;
        // Вибрация
        public final boolean vibrateEnabled;
        public final int     pulseDurationMs;
        public final int     dutyCyclePercent;       // пауза = pulseDuration * duty/100
        public final int     pulseCount;             // импульсов в серии
        public final int     pauseBetweenSeriesMs;
        public final int     seriesCount;
        public final boolean vibrateScreenOffOnly;

        public FeedbackConfig(
                boolean soundSuccessEnabled, String soundSuccessUri,
                int soundSuccessVolume, boolean soundSuccessScreenOffOnly,
                boolean soundLostEnabled, String soundLostUri,
                int soundLostVolume, boolean soundLostScreenOffOnly,
                boolean vibrateEnabled, int pulseDurationMs,
                int dutyCyclePercent, int pulseCount,
                int pauseBetweenSeriesMs, int seriesCount,
                boolean vibrateScreenOffOnly) {
            this.soundSuccessEnabled      = soundSuccessEnabled;
            this.soundSuccessUri          = soundSuccessUri;
            this.soundSuccessVolume       = soundSuccessVolume;
            this.soundSuccessScreenOffOnly= soundSuccessScreenOffOnly;
            this.soundLostEnabled         = soundLostEnabled;
            this.soundLostUri             = soundLostUri;
            this.soundLostVolume          = soundLostVolume;
            this.soundLostScreenOffOnly   = soundLostScreenOffOnly;
            this.vibrateEnabled           = vibrateEnabled;
            this.pulseDurationMs          = pulseDurationMs;
            this.dutyCyclePercent         = dutyCyclePercent;
            this.pulseCount               = pulseCount;
            this.pauseBetweenSeriesMs     = pauseBetweenSeriesMs;
            this.seriesCount              = seriesCount;
            this.vibrateScreenOffOnly     = vibrateScreenOffOnly;
        }
    }

    public FeedbackConfig getFeedbackConfig() {
        return new FeedbackConfig(
                prefs.getBoolean("fb_snd_success_on",   false),
                prefs.getString ("fb_snd_success_uri",  ""),
                prefs.getInt    ("fb_snd_success_vol",  80),
                prefs.getBoolean("fb_snd_success_soff", false),
                prefs.getBoolean("fb_snd_lost_on",      false),
                prefs.getString ("fb_snd_lost_uri",     ""),
                prefs.getInt    ("fb_snd_lost_vol",     80),
                prefs.getBoolean("fb_snd_lost_soff",    false),
                prefs.getBoolean("fb_vib_on",           false),
                prefs.getInt    ("fb_vib_pulse_ms",     200),
                prefs.getInt    ("fb_vib_duty_pct",     50),
                prefs.getInt    ("fb_vib_pulses",       3),
                prefs.getInt    ("fb_vib_pause_ms",     800),
                prefs.getInt    ("fb_vib_series",       1),
                prefs.getBoolean("fb_vib_soff",         false));
    }

    public void saveFeedbackConfig(FeedbackConfig c) {
        prefs.edit()
                .putBoolean("fb_snd_success_on",   c.soundSuccessEnabled)
                .putString ("fb_snd_success_uri",  c.soundSuccessUri   == null ? "" : c.soundSuccessUri)
                .putInt    ("fb_snd_success_vol",  c.soundSuccessVolume)
                .putBoolean("fb_snd_success_soff", c.soundSuccessScreenOffOnly)
                .putBoolean("fb_snd_lost_on",      c.soundLostEnabled)
                .putString ("fb_snd_lost_uri",     c.soundLostUri      == null ? "" : c.soundLostUri)
                .putInt    ("fb_snd_lost_vol",      c.soundLostVolume)
                .putBoolean("fb_snd_lost_soff",    c.soundLostScreenOffOnly)
                .putBoolean("fb_vib_on",           c.vibrateEnabled)
                .putInt    ("fb_vib_pulse_ms",     c.pulseDurationMs)
                .putInt    ("fb_vib_duty_pct",     c.dutyCyclePercent)
                .putInt    ("fb_vib_pulses",       c.pulseCount)
                .putInt    ("fb_vib_pause_ms",     c.pauseBetweenSeriesMs)
                .putInt    ("fb_vib_series",       c.seriesCount)
                .putBoolean("fb_vib_soff",         c.vibrateScreenOffOnly)
                .apply();
    }

    /** URI индивидуального звука правила (переопределяет общий звук успеха). */
    public String getRuleSoundUri(String ruleId) {
        if (ruleId == null || ruleId.length() == 0) return null;
        return prefs.getString("fb_rule_snd_" + ruleId, null);
    }

    public void setRuleSoundUri(String ruleId, String uri) {
        if (ruleId == null || ruleId.length() == 0) return;
        if (uri == null || uri.length() == 0) {
            prefs.edit().remove("fb_rule_snd_" + ruleId).apply();
        } else {
            prefs.edit().putString("fb_rule_snd_" + ruleId, uri).apply();
        }
    }


    // ---------- Логирование всех подключений ----------

    public static class AllConnectionsLogConfig {
        /** Записывать абсолютно все подключения (не только без правила). */
        public final boolean enabled;
        /** Дополнительно писать в локальный файл. */
        public final boolean localEnabled;
        /**
         * Путь к локальному файлу. Пустая строка = стандартный путь
         * Documents/all_connections.txt. На Android 10+ произвольный путь
         * работает только если приложению выдано MANAGE_EXTERNAL_STORAGE
         * или путь внутри getExternalFilesDir — поэтому лучше оставлять пустым.
         */
        public final String localPath;

        public AllConnectionsLogConfig(boolean enabled, boolean localEnabled, String localPath) {
            this.enabled      = enabled;
            this.localEnabled = localEnabled;
            this.localPath    = localPath == null ? "" : localPath;
        }
    }

    public AllConnectionsLogConfig getAllConnectionsLogConfig() {
        return new AllConnectionsLogConfig(
                prefs.getBoolean("acl_enabled",       false),
                prefs.getBoolean("acl_local_enabled", false),
                prefs.getString ("acl_local_path",    ""));
    }

    public void saveAllConnectionsLogConfig(boolean enabled, boolean localEnabled, String localPath) {
        prefs.edit()
                .putBoolean("acl_enabled",       enabled)
                .putBoolean("acl_local_enabled", localEnabled)
                .putString ("acl_local_path",    localPath == null ? "" : localPath)
                .apply();
    }


}
