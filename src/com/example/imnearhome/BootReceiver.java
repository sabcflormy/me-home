package com.example.imnearhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            // startService() достаточно и на новых Android: сервис сам вызывает
            // startForeground() в onCreate() сразу после запуска (классический
            // до-Oreo паттерн, работает и как fallback на новых версиях).
            // BOOT_COMPLETED, в отличие от произвольного фонового триггера,
            // относится к разрешённым исключениям для запуска из фона.
            context.startService(new Intent(context, HomeAutomationService.class));
        }
    }
}
