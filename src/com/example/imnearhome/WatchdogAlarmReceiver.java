package com.example.imnearhome;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Второй, независимый от WatchdogJobService уровень защиты — другой
 * системный механизм (AlarmManager), другая подсистема ОС. Смысл в
 * избыточности: если прошивка научилась душить один механизм, велика
 * вероятность, что второй всё ещё сработает.
 *
 * Используется setAndAllowWhileIdle (НЕ "Exact"-вариант) специально, чтобы не
 * требовать разрешение SCHEDULE_EXACT_ALARM (с Android 13 его выдаёт только
 * сам пользователь через отдельный экран) — нам не нужна точность до секунды,
 * достаточно "плюс-минус где-то раз в 15-20 минут".
 */
public class WatchdogAlarmReceiver extends BroadcastReceiver {

    private static final int REQUEST_CODE = 4300;
    private static final long INTERVAL_MS = 17 * 60 * 1000L; // немного не совпадает с JobScheduler намеренно

    @Override
    public void onReceive(Context context, Intent intent) {
        Logger.log(context, "WatchdogAlarmReceiver: проверка (AlarmManager)");
        if (!UiUtils.isServiceRunning(context)) {
            Logger.log(context, "WatchdogAlarmReceiver: служба не работает — перезапускаю");
            UiUtils.startHomeAutomationService(context);
        }
        scheduleNext(context);
    }

    public static void scheduleNext(Context context) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent intent = new Intent(context, WatchdogAlarmReceiver.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);
            long triggerAt = System.currentTimeMillis() + INTERVAL_MS;
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (Exception ignored) {
        }
    }
}
