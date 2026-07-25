package com.example.imnearhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Перезапускает службу и переустанавливает сторожей (JobScheduler + Alarm)
 * при двух событиях, которые остаются исключением из ограничения Android 8+
 * на доставку implicit-broadcast'ов не запущенным приложениям:
 *  - BOOT_COMPLETED (телефон перезагрузили)
 *  - MY_PACKAGE_REPLACED (приложение только что обновили — свежая версия
 *    может быть установлена в любой момент, не только на старте телефона)
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            Logger.log(context, "BootReceiver: " + action + " — запускаю службу и сторожей");
            context.startService(new Intent(context, HomeAutomationService.class));
            WatchdogJobService.schedule(context);
            WatchdogAlarmReceiver.scheduleNext(context);
        }
    }
}
