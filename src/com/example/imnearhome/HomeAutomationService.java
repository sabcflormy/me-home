package com.example.imnearhome;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.IBinder;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Foreground-сервис без единой строчки AndroidX — только платформенный SDK,
 * т.к. собираем без Gradle/Maven и без доступа к google-репозиторию.
 *
 * Очередь повторных попыток: иногда Wi-Fi подключается раньше, чем
 * появляется реальный интернет (роутер грузится, нет выхода наружу и т.п.),
 * и SSH-команда не проходит. Если это случилось, правило кладётся в очередь
 * и повторяется при первом же подтверждённом интернете — неважно, через
 * какую сеть (Wi-Fi, мобильный интернет, другая точка доступа).
 */
public class HomeAutomationService extends Service {

    private static final int NOTIFICATION_ID = 42;
    private static final String CHANNEL_ID = "home_automation_channel";
    private static final int MAX_RETRY_ATTEMPTS = 5;

    private ConnectivityManager connectivityManager;
    private ExecutorService executor;
    private static final long TRIGGER_COOLDOWN_MS = 5 * 60 * 1000L; // 5 минут — окно подавления повторов для ОДНОГО правила
    private static final long MIN_GENUINE_GAP_MS = 25 * 1000L; // разрыв связи короче этого — считаем "морганием", не настоящим уходом

    private static class PendingRetry {
        final CredentialsStore.TriggerRule rule;
        final String ssid;
        int attempts = 0;

        PendingRetry(CredentialsStore.TriggerRule rule, String ssid) {
            this.rule = rule;
            this.ssid = ssid;
        }
    }

    private final List<PendingRetry> pendingRetries = new ArrayList<PendingRetry>();

    private final ConnectivityManager.NetworkCallback wifiCallback =
            new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(Network network) {
            Logger.log(getApplicationContext(), "onAvailable: сеть появилась, проверяю тип");
            NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(network);
            if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                Logger.log(getApplicationContext(), "onAvailable: это не Wi-Fi (или caps=null), игнорирую");
                return;
            }

            String ssid = currentSsid();
            Logger.log(getApplicationContext(), "onAvailable: определён SSID = " + ssid);
            if (ssid == null) {
                Logger.log(getApplicationContext(), "SSID не удалось прочитать — проверьте разрешение геолокации и что служба геолокации включена");
                return;
            }

            CredentialsStore store = new CredentialsStore(getApplicationContext());
            CredentialsStore.TriggerRule rule = store.findRuleForSsid(ssid);

            // Лог всех подключений (если включён в настройках)
            {
                CredentialsStore.AllConnectionsLogConfig acl =
                        store.getAllConnectionsLogConfig();
                if (acl.enabled) {
                    String ruleLabel = rule != null ? rule.label : null;
                    String localPath = acl.localEnabled ? acl.localPath : null;
                    Logger.logAllConnection(getApplicationContext(), ssid, ruleLabel, localPath);
                }
            }

            if (rule == null) {
                Logger.log(getApplicationContext(), "Для SSID \"" + ssid + "\" нет сохранённого правила — проверьте точное совпадение имени сети");
                handleCatchAll(ssid);
                return;
            }

            // Cooldown привязан к ПРАВИЛУ (его id) — правило может объединять
            // несколько разных SSID в одну группу (см. RouterRulesActivity),
            // так что переключение между НИМИ не считается новым событием.
            // Но если разрыв связи был достаточно долгим — считаем это
            // настоящим новым событием (ушёл и вернулся, пусть даже быстро)
            // и срабатываем сразу, даже если cooldown ещё не истёк.
            long sinceLoss = System.currentTimeMillis() - getLastLostTime();
            boolean genuineNewArrival = sinceLoss >= MIN_GENUINE_GAP_MS;

            if (!genuineNewArrival && recentlyTriggered(rule.id)) {
                Logger.log(getApplicationContext(), "Правило \"" + rule.label + "\" уже срабатывало недавно, а разрыв связи был коротким ("
                        + (sinceLoss / 1000) + " сек) — похоже на моргание между сетями, пропускаю SSID \"" + ssid + "\"");
                return;
            }
            markTriggered(rule.id);
            onWifiConnected(ssid, rule);
        }

        @Override
        public void onLost(Network network) {
            Logger.log(getApplicationContext(), "onLost: сеть потеряна");
            markLostNow();
        }
    };

    /**
     * Отдельный колбэк без привязки к Wi-Fi — следит за любой сетью (Wi-Fi,
     * мобильный интернет, что угодно), у которой Android подтвердил реальный
     * рабочий интернет (NET_CAPABILITY_VALIDATED). Именно это событие
     * означает "теперь можно повторить то, что раньше не прошло".
     */
    private final ConnectivityManager.NetworkCallback internetCallback =
            new ConnectivityManager.NetworkCallback() {
        @Override
        public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                retryPendingIfAny();
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        Logger.log(getApplicationContext(), "=== Служба HomeAutomationService: onCreate (запуск) ===");
        executor = Executors.newSingleThreadExecutor();
        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        startInForeground();

        NetworkRequest wifiRequest = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build();
        connectivityManager.registerNetworkCallback(wifiRequest, wifiCallback);

        NetworkRequest internetRequest = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        connectivityManager.registerNetworkCallback(internetRequest, internetCallback);

        Logger.log(getApplicationContext(), "NetworkCallback-и зарегистрированы (Wi-Fi + проверка интернета для повторных попыток)");

        // Два независимых уровня защиты от того, что MIUI/HyperOS убивает
        // службу: JobScheduler (системный механизм) и AlarmManager (другая
        // подсистема) — оба проверяют раз в ~15-17 минут, жива ли служба,
        // и поднимают её заново, если нет. Ни один способ не переживает
        // всех прошивок в одиночку, поэтому их два.
        WatchdogJobService.schedule(getApplicationContext());
        WatchdogAlarmReceiver.scheduleNext(getApplicationContext());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        Logger.log(getApplicationContext(), "=== Служба HomeAutomationService: onDestroy (остановлена системой или пользователем) ===");
        try {
            connectivityManager.unregisterNetworkCallback(wifiCallback);
        } catch (Exception ignored) {
        }
        try {
            connectivityManager.unregisterNetworkCallback(internetCallback);
        } catch (Exception ignored) {
        }
        executor.shutdownNow();
        super.onDestroy();
    }

    private String currentSsid() {
        WifiManager wifiManager =
                (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiInfo info = wifiManager.getConnectionInfo();
        if (info == null) return null;
        String ssid = info.getSSID();
        if (ssid == null || ssid.equals("<unknown ssid>")) return null;
        if (ssid.startsWith("\"") && ssid.endsWith("\"")) {
            ssid = ssid.substring(1, ssid.length() - 1);
        }
        return ssid;
    }

    private boolean recentlyTriggered(String ruleId) {
        android.content.SharedPreferences prefs =
                getApplicationContext().getSharedPreferences("trigger_state", Context.MODE_PRIVATE);
        long last = prefs.getLong("last_fired_rule_" + ruleId, 0);
        return System.currentTimeMillis() - last < TRIGGER_COOLDOWN_MS;
    }

    private void markTriggered(String ruleId) {
        android.content.SharedPreferences prefs =
                getApplicationContext().getSharedPreferences("trigger_state", Context.MODE_PRIVATE);
        prefs.edit().putLong("last_fired_rule_" + ruleId, System.currentTimeMillis()).apply();
    }

    private long getLastLostTime() {
        android.content.SharedPreferences prefs =
                getApplicationContext().getSharedPreferences("trigger_state", Context.MODE_PRIVATE);
        return prefs.getLong("last_lost_any", 0);
    }

    private void markLostNow() {
        FeedbackPlayer.onWifiLost(getApplicationContext());
        android.content.SharedPreferences prefs =
                getApplicationContext().getSharedPreferences("trigger_state", Context.MODE_PRIVATE);
        prefs.edit().putLong("last_lost_any", System.currentTimeMillis()).apply();
    }

    private void handleCatchAll(final String ssid) {
        final CredentialsStore store = new CredentialsStore(getApplicationContext());
        CredentialsStore.CatchAllConfig cfg = store.getCatchAllConfig();
        if (!cfg.enabled) return;

        Logger.logConnection(getApplicationContext(), ssid);

        if (cfg.routerId != null && cfg.routerId.length() > 0) {
            final CredentialsStore.RouterProfile router = store.findRouter(cfg.routerId);
            if (router == null) return;
            final String line = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date()) + " | SSID: " + ssid;
            final String remotePath = cfg.remotePath;
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    SshExecutor.Result r = SftpUploader.appendLine(router, remotePath, line);
                    Logger.log(getApplicationContext(), r.success
                            ? "Все другие: отправлено по SFTP (" + ssid + ")"
                            : "Все другие: SFTP ошибка (" + ssid + "): " + r.error);
                }
            });
        }
    }

    private void onWifiConnected(final String ssid, final CredentialsStore.TriggerRule rule) {
        final CredentialsStore store = new CredentialsStore(getApplicationContext());

        final boolean isLocal = CredentialsStore.TriggerRule.EXEC_LOCAL.equals(rule.executionMode);
        final CredentialsStore.RouterProfile router = isLocal ? null : store.findRouter(rule.routerId);
        if (!isLocal && router == null) {
            Logger.log(getApplicationContext(), "У правила \"" + rule.label + "\" не выбран роутер (или он был удалён) — нечего выполнять");
            return;
        }

        Logger.log(getApplicationContext(), "Найдено правило \"" + rule.label + "\" ("
                + (isLocal ? "локально, root" : "роутер \"" + router.alias + "\", " + router.addresses.size() + " адрес(ов)") + ")");

        final String fullCommand = rule.command + " " + SshExecutor.shellQuote(ssid);

        executor.execute(new Runnable() {
            @Override
            public void run() {
                SshExecutor.Result result;
                try {
                    result = isLocal
                            ? LocalExecutor.runCommand(fullCommand)
                            : SshExecutor.runCommandWithFailover(router, fullCommand);
                } catch (Throwable t) {
                    result = SshExecutor.Result.fail(t.getClass().getSimpleName() + ": " + t.getMessage());
                }
                Logger.log(getApplicationContext(), result.success
                        ? (isLocal ? "Локально выполнено успешно. Вывод: " : "SSH выполнено успешно. Вывод: ") + result.output
                        : (isLocal ? "ЛОКАЛЬНАЯ ОШИБКА: " : "SSH ОШИБКА: ") + result.error);
                updateNotification(result.success
                        ? "Выполнено: " + rule.label
                        : "Ошибка (\"" + rule.label + "\"): " + result.error);
                if (result.success) {
                    FeedbackPlayer.onRuleSuccess(getApplicationContext(), rule.id);
                }

                // Локальное выполнение не зависит от сети — если оно не удалось,
                // это не проблема связи, повтор "когда появится интернет" не поможет.
                if (!result.success && !isLocal) {
                    synchronized (pendingRetries) {
                        pendingRetries.add(new PendingRetry(rule, ssid));
                    }
                    Logger.log(getApplicationContext(),
                            "Правило \"" + rule.label + "\" поставлено в очередь на повтор — сработает при первом же подтверждённом интернете");
                }
            }
        });
    }

    private void retryPendingIfAny() {
        final List<PendingRetry> toRetry;
        synchronized (pendingRetries) {
            if (pendingRetries.isEmpty()) return;
            toRetry = new ArrayList<PendingRetry>(pendingRetries);
        }

        final CredentialsStore store = new CredentialsStore(getApplicationContext());

        for (final PendingRetry pending : toRetry) {
            final CredentialsStore.RouterProfile router = store.findRouter(pending.rule.routerId);
            if (router == null) {
                synchronized (pendingRetries) {
                    pendingRetries.remove(pending);
                }
                Logger.log(getApplicationContext(), "Правило \"" + pending.rule.label
                        + "\" снято с очереди — роутер больше не найден");
                continue;
            }
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    Logger.log(getApplicationContext(), "Повтор правила \"" + pending.rule.label
                            + "\" (попытка " + (pending.attempts + 1) + "/" + MAX_RETRY_ATTEMPTS + ") — интернет подтверждён");
                    String fullCommand = pending.rule.command + " " + SshExecutor.shellQuote(pending.ssid);
                    SshExecutor.Result result;
                    try {
                        result = SshExecutor.runCommandWithFailover(router, fullCommand);
                    } catch (Throwable t) {
                        result = SshExecutor.Result.fail(t.getClass().getSimpleName() + ": " + t.getMessage());
                    }

                    if (result.success) {
                        synchronized (pendingRetries) {
                            pendingRetries.remove(pending);
                        }
                        Logger.log(getApplicationContext(), "Повтор правила \"" + pending.rule.label + "\" удался. Вывод: " + result.output);
                        updateNotification("Выполнено (повтор): " + pending.rule.label);
                    } else {
                        pending.attempts++;
                        Logger.log(getApplicationContext(), "Повтор правила \"" + pending.rule.label
                                + "\" снова не удался: " + result.error);
                        if (pending.attempts >= MAX_RETRY_ATTEMPTS) {
                            synchronized (pendingRetries) {
                                pendingRetries.remove(pending);
                            }
                            Logger.log(getApplicationContext(), "Правило \"" + pending.rule.label
                                    + "\" снято с очереди — исчерпаны попытки (" + MAX_RETRY_ATTEMPTS + ")");
                        }
                    }
                }
            });
        }
    }

    private void startInForeground() {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try {
                Class<?> channelClass = Class.forName("android.app.NotificationChannel");
                Constructor<?> ctor = channelClass.getConstructor(String.class, CharSequence.class, int.class);
                Object channel = ctor.newInstance(CHANNEL_ID, "Мониторинг Wi-Fi", 2 /* IMPORTANCE_LOW */);
                Object nm = getSystemService(NOTIFICATION_SERVICE);
                nm.getClass().getMethod("createNotificationChannel", channelClass).invoke(nm, channel);
            } catch (Exception ignored) {
            }
        }
        startForeground(NOTIFICATION_ID, buildNotification("Слежу за подключением к домашней сети"));
    }

    private void updateNotification(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIFICATION_ID, buildNotification(text));
    }

    @SuppressWarnings("deprecation")
    private Notification buildNotification(String text) {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try {
                Constructor<Notification.Builder> ctor =
                        Notification.Builder.class.getConstructor(android.content.Context.class, String.class);
                Notification.Builder builder = ctor.newInstance(this, CHANNEL_ID);
                builder.setContentTitle("Me home")
                        .setContentText(text)
                        .setSmallIcon(R.drawable.ic_stat_home)
                        .setOngoing(true);
                return builder.build();
            } catch (Exception ignored) {
            }
        }
        Notification.Builder builder = new Notification.Builder(this);
        builder.setContentTitle("Me home")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_stat_home)
                .setOngoing(true);
        return builder.build();
    }
}
