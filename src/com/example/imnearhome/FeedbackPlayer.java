package com.example.imnearhome;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

public class FeedbackPlayer {

    /** Срабатывание правила: звук + вибрация согласно настройкам. */
    public static void onRuleSuccess(Context context, String ruleId) {
        CredentialsStore.FeedbackConfig cfg = new CredentialsStore(context).getFeedbackConfig();
        if (cfg.vibrateEnabled) vibrate(context, cfg, false);
        if (cfg.soundSuccessEnabled) {
            String uri = new CredentialsStore(context).getRuleSoundUri(ruleId);
            if (uri == null || uri.length() == 0) uri = cfg.soundSuccessUri;
            playSound(context, uri, cfg.soundSuccessVolume, cfg.soundSuccessScreenOffOnly);
        }
    }

    /** Потеря Wi-Fi: звук согласно настройкам. */
    public static void onWifiLost(Context context) {
        CredentialsStore.FeedbackConfig cfg = new CredentialsStore(context).getFeedbackConfig();
        if (cfg.soundLostEnabled)
            playSound(context, cfg.soundLostUri, cfg.soundLostVolume, cfg.soundLostScreenOffOnly);
    }

    /**
     * ТЕСТ вибрации — обходит проверку screenOffOnly.
     * Читает текущие параметры напрямую из cfg.
     */
    public static void testVibration(Context context) {
        CredentialsStore.FeedbackConfig cfg = new CredentialsStore(context).getFeedbackConfig();
        vibrate(context, cfg, true); // forceIgnoreScreenOff = true
    }

    /**
     * ТЕСТ звука — воспроизводит указанный URI немедленно,
     * обходит screenOffOnly. Громкость 100%.
     */
    public static void testSound(Context context, String uri) {
        if (uri == null || uri.length() == 0) return;
        playSound(context, uri, 100, false);
    }

    // ─────────────────────────────────────────────────────────────────

    private static boolean isScreenOff(Context context) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return pm != null && !pm.isInteractive();
    }

    private static void playSound(Context context, String uriString,
                                  int volumePct, boolean screenOffOnly) {
        if (uriString == null || uriString.length() == 0) return;
        if (screenOffOnly && !isScreenOff(context)) return;
        Uri uri;
        try { uri = Uri.parse(uriString); } catch (Exception e) { return; }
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
                @Override public void onCompletion(MediaPlayer p) { p.release(); }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer p, int w, int e) { p.release(); return true; }
            });
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) { p.start(); }
            });
            mp.prepareAsync();
        } catch (Exception e) {
            mp.release();
            Logger.log(context, "FeedbackPlayer звук: " + e.getMessage());
        }
    }

    private static void vibrate(Context context, CredentialsStore.FeedbackConfig cfg,
                                boolean forceIgnoreScreenOff) {
        if (!forceIgnoreScreenOff && cfg.vibrateScreenOffOnly && !isScreenOff(context)) return;
        Vibrator vib = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        if (vib == null || !vib.hasVibrator()) return;

        int pulseDur  = Math.max(10, cfg.pulseDurationMs);
        int gapDur    = Math.max(10, (int)(pulseDur * cfg.dutyCyclePercent / 100.0));
        int pulses    = Math.max(1, cfg.pulseCount);
        int series    = Math.max(1, cfg.seriesCount);
        int seriesPause = Math.max(0, cfg.pauseBetweenSeriesMs);

        int size = series * pulses * 2;
        long[] timings = new long[size];
        int[]  amps    = new int[size];
        int idx = 0;
        for (int s = 0; s < series; s++) {
            for (int p = 0; p < pulses; p++) {
                timings[idx] = pulseDur; amps[idx] = 200; idx++;
                boolean lastInSeries = (p == pulses - 1);
                boolean lastSeries   = (s == series - 1);
                timings[idx] = (lastInSeries && !lastSeries) ? seriesPause : gapDur;
                amps[idx] = 0; idx++;
            }
        }
        try {
            vib.vibrate(VibrationEffect.createWaveform(timings, amps, -1));
        } catch (Exception e) {
            Logger.log(context, "FeedbackPlayer вибрация: " + e.getMessage());
        }
    }
}
