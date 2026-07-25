package com.example.imnearhome;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Один из нескольких независимых уровней защиты от того, что MIUI/HyperOS
 * убивает foreground-службу. JobScheduler — системный механизм, который
 * производители обычно не трогают так же агрессивно, как обычные процессы,
 * т.к. это часть самой ОС. Минимальный интервал периодического задания —
 * 15 минут (ограничение самого Android, не наше).
 *
 * setPersisted(true) — задание переживёт перезагрузку телефона само по себе,
 * без участия BootReceiver (хотя BootReceiver у нас есть тоже, для
 * немедленного запуска сразу после загрузки, а не через 15 минут ожидания).
 */
public class WatchdogJobService extends JobService {

    private static final int JOB_ID = 4200;
    private static final long INTERVAL_MS = 15 * 60 * 1000L; // минимум, который разрешает Android

    public static void schedule(Context context) {
        try {
            JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler == null) return;
            ComponentName component = new ComponentName(context, WatchdogJobService.class);
            JobInfo jobInfo = new JobInfo.Builder(JOB_ID, component)
                    .setPeriodic(INTERVAL_MS)
                    .setPersisted(true)
                    .build();
            scheduler.schedule(jobInfo);
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        Logger.log(getApplicationContext(), "WatchdogJobService: проверка (JobScheduler)");
        if (!UiUtils.isServiceRunning(getApplicationContext())) {
            Logger.log(getApplicationContext(), "WatchdogJobService: служба не работает — перезапускаю");
            UiUtils.startHomeAutomationService(getApplicationContext());
        }
        jobFinished(params, false);
        return false; // работа уже сделана синхронно, отдельный поток не нужен
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
