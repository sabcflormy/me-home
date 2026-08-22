package com.example.imnearhome;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

/**
 * Воспроизводит звук и вибрацию при срабатывании правила (успех) или
 * при потере Wi-Fi сети. Управляется через FeedbackConfig из CredentialsStore.
 *
 * Звук идёт через MediaPlayer (не через канал уведомлений!) — это позволяет
 * управлять громкостью программно в процентах 0-100, независимо от системного
 * регулятора громкости уведомлений.
 *
 * Без лямбд — совместимо с dalvik-exchange.
 */
public class FeedbackPlayer {

    /** Вызывается после успешного выполнения правила. */
    public static void onRuleSuccess(Context context, String ruleId) {
        CredentialsStore.FeedbackConfig cfg = new CredentialsStore(context).getFeedbackConfig();

        // Вибрация
        if (cfg.vibrateEnabled) {
            vibrate(context, cfg);
        }

        // Звук: индивидуальный звук правила переопределяет общий звук успеха
        if (cfg.soundSuccessEnabled) {
            String uri = new CredentialsStore(context).getRuleSoundUri(ruleId);
            if (uri == null || uri.length() == 0) {
                uri = cfg.soundSuccessUri;
            }
            playSound(context, uri, cfg.soundSuccessVolume, cfg.soundSuccessScreenOffOnly);
        }
    }

    /** Вызывается при потере Wi-Fi сети (onLost). */
    public static void onWifiLost(Context context) {
        CredentialsStore.FeedbackConfig cfg = new CredentialsStore(context).getFeedbackConfig();

        if (cfg.soundLostEnabled) {
            playSound(context, cfg.soundLostUri, cfg.soundLostVolume, cfg.soundLostScreenOffOnly);
        }
    }

    // ----------------------------------------------------------------

    private static boolean isScreenOff(Context context) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return pm != null && !pm.isInteractive();
    }

    private static void playSound(Context context, String uriString,
                                  int volumePct, boolean screenOffOnly) {
        if (uriString == null || uriString.length() == 0) return;
        if (screenOffOnly && !isScreenOff(context)) return;

        Uri uri;
        try {
            uri = Uri.parse(uriString);
        } catch (Exception e) {
            Logger.log(context, "FeedbackPlayer: неверный URI звука: " + uriString);
            return;
        }

        final float vol = Math.max(0f, Math.min(1f, volumePct / 100f));
        final MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mp.setDataSource(context, uri);
            mp.setVolume(vol, vol);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer player) {
                    player.release();
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer player, int what, int extra) {
                    player.release();
                    return true;
                }
            });
            mp.prepareAsync();
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer player) {
                    player.start();
                }
            });
        } catch (Exception e) {
            mp.release();
            Logger.log(context, "FeedbackPlayer: ошибка воспроизведения: " + e.getMessage());
        }
    }

    private static void vibrate(Context context, CredentialsStore.FeedbackConfig cfg) {
        if (cfg.vibrateScreenOffOnly && !isScreenOff(context)) return;

        Vibrator vib = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        if (vib == null || !vib.hasVibrator()) return;

        // Строим паттерн: пульс длительностью pulseDurationMs с паузой
        // pulseDurationMs * (dutyCyclePercent / 100). В серии pulseCount
        // импульсов, между сериями pauseBetweenSeriesMs. Всего seriesCount серий.
        //
        // Формат VibrationEffect.createWaveform(timings[], amplitudes[], repeat):
        //   timings[0]  = пауза перед первым импульсом (0)
        //   timings[1]  = длительность импульса
        //   timings[2]  = пауза между импульсами
        //   ...
        // repeat = -1 (не повторять)

        int pulseDuration = Math.max(10, cfg.pulseDurationMs);
        int gapDuration = Math.max(10,
                (int) (pulseDuration * (cfg.dutyCyclePercent / 100.0)));
        int pulseCount = Math.max(1, cfg.pulseCount);
        int seriesCount = Math.max(1, cfg.seriesCount);
        int pauseBetweenSeries = Math.max(0, cfg.pauseBetweenSeriesMs);

        // Один цикл серии: N импульсов с паузами между ними
        // Между сериями — длинная пауза (pauseBetweenSeries)
        // Итого элементов: серия * (1 импульс + 1 пауза), плюс между сериями
        // Структура: [on, off, on, off, ... pause, on, off, ...]
        int elementsPerSeries = pulseCount * 2; // on+off на каждый импульс
        int totalElements = seriesCount * elementsPerSeries;
        // Между сериями вставляем удлинённую паузу (заменяем последний off)
        // Но для простоты: строим плоский список

        long[] timings;
        int[] amplitudes;

        // Считаем суммарный размер
        int size = 0;
        for (int s = 0; s < seriesCount; s++) {
            for (int p = 0; p < pulseCount; p++) {
                size += 2; // on + off
            }
        }

        timings = new long[size];
        amplitudes = new int[size];

        int idx = 0;
        for (int s = 0; s < seriesCount; s++) {
            for (int p = 0; p < pulseCount; p++) {
                timings[idx] = pulseDuration;
                amplitudes[idx] = 200; // сила: 0-255
                idx++;

                boolean lastInSeries = (p == pulseCount - 1);
                boolean lastSeries = (s == seriesCount - 1);
                long pause = (lastInSeries && !lastSeries)
                        ? pauseBetweenSeries
                        : gapDuration;
                timings[idx] = pause;
                amplitudes[idx] = 0;
                idx++;
            }
        }

        try {
            vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1));
        } catch (Exception e) {
            Logger.log(context, "FeedbackPlayer: ошибка вибрации: " + e.getMessage());
        }
    }
}
